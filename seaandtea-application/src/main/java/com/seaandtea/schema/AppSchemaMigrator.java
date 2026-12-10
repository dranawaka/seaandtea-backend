package com.seaandtea.schema;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Moves application tables from {@code public} into {@link AppSchema} before Liquibase
 * and Hibernate open them. Liquibase is off on the deployed app, so this runs on startup.
 * The statements are qualified and safe to run more than once.
 */
@Component("appSchemaMigrator")
@RequiredArgsConstructor
@Slf4j
public class AppSchemaMigrator implements InitializingBean {

    static final List<String> TABLES = List.of(
            "users", "guides", "guide_languages", "guide_specialties",
            "tours", "tour_images", "bookings", "reviews", "payments", "messages",
            "products", "product_images", "carts", "cart_items",
            "news_posts", "news_post_comments", "news_post_likes", "homepage_slider_images", "wishlists",
            "destinations", "activities", "activity_season_month", "activity_sources", "activity_images",
            "activity_tour_categories", "activity_nearby_destinations",
            "events", "event_occurrences", "event_sources", "event_images", "event_tags", "event_interest",
            "restaurants", "restaurant_cuisines", "restaurant_dietary", "restaurant_sources", "restaurant_images",
            "tour_thing_links",
            "agency", "agency_language", "agency_region", "agency_member", "agency_invite", "agency_document",
            "agency_admin_note", "guide_licence", "listing_fee", "audit_event", "tour_eligible_guide",
            "availability_block", "commission_rule", "booking_split",
            "page_view_daily", "traffic_presence",
            "conversation", "conversation_participant", "chat_block", "conversation_report", "report_excerpt",
            "user_chat_counter", "booking_event", "booking_admin_note", "notification_outbox",
            "notification_preference", "reminder_log", "app_setting", "chat_rate_bucket",
            "contact_message"
    );

    private final DataSource dataSource;
    private final AppSchema appSchema;

    @Override
    public void afterPropertiesSet() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            if (product == null || !product.toLowerCase().contains("postgres")) {
                return;
            }
            String schema = appSchema.schema();
            if ("public".equalsIgnoreCase(schema)) {
                return;
            }
            boolean previous = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute(moveSql(schema));
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(previous);
            }
            rememberSearchPath(connection, schema);
        }
    }

    /**
     * Transaction-mode pooler drops session settings between statements. A role default
     * is what each new server session starts with, so unqualified SQL still finds the app schema.
     */
    private void rememberSearchPath(Connection connection, String schema) {
        try {
            String role;
            String database;
            try (Statement query = connection.createStatement();
                 ResultSet row = query.executeQuery("SELECT current_user, current_database()")) {
                if (!row.next()) {
                    return;
                }
                role = row.getString(1);
                database = row.getString(2);
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER ROLE " + quote(role)
                        + " IN DATABASE " + quote(database)
                        + " SET search_path TO " + AppSchema.ident(schema) + ", public");
            }
            log.info("Application schema is {}. Existing public tables were moved there.", schema);
        } catch (SQLException ex) {
            log.warn("Application tables are in {}, but the login role search_path was not updated: {}",
                    schema, ex.getMessage());
        }
    }

    static String moveSql(String schema) {
        String safeSchema = AppSchema.ident(schema);
        StringBuilder tables = new StringBuilder();
        for (String table : TABLES) {
            String safe = AppSchema.ident(table);
            if (tables.length() > 0) {
                tables.append(',');
            }
            tables.append('\'').append(safe).append('\'');
        }
        // ALTER TABLE ... SET SCHEMA also moves indexes and identity sequences owned by the table.
        return "DO $$\n"
                + "DECLARE\n"
                + "    app_schema text := '" + safeSchema + "';\n"
                + "    rel text;\n"
                + "BEGIN\n"
                + "    EXECUTE format('CREATE SCHEMA IF NOT EXISTS %I', app_schema);\n"
                + "    FOREACH rel IN ARRAY ARRAY[" + tables + "]\n"
                + "    LOOP\n"
                + "        IF EXISTS (\n"
                + "            SELECT 1 FROM information_schema.tables t\n"
                + "            WHERE t.table_schema = 'public' AND t.table_name = rel AND t.table_type = 'BASE TABLE'\n"
                + "        ) AND EXISTS (\n"
                + "            SELECT 1 FROM information_schema.tables t\n"
                + "            WHERE t.table_schema = app_schema AND t.table_name = rel AND t.table_type = 'BASE TABLE'\n"
                + "        ) THEN\n"
                + "            RAISE EXCEPTION 'Table % exists in both public and %', rel, app_schema;\n"
                + "        ELSIF EXISTS (\n"
                + "            SELECT 1 FROM information_schema.tables t\n"
                + "            WHERE t.table_schema = 'public' AND t.table_name = rel AND t.table_type = 'BASE TABLE'\n"
                + "        ) THEN\n"
                + "            EXECUTE format('ALTER TABLE public.%I SET SCHEMA %I', rel, app_schema);\n"
                + "        END IF;\n"
                + "    END LOOP;\n"
                + "END $$;\n";
    }

    private static String quote(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Missing SQL name");
        }
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }
}
