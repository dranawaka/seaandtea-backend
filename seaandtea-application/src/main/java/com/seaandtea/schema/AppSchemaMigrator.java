package com.seaandtea.schema;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Lazy;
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
 * Production turns on lazy init, which would otherwise skip a bean nobody injects.
 * The statements are qualified and safe to run more than once.
 */
@Component("appSchemaMigrator")
@Lazy(false)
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

    /**
     * Production sets the shared login role's search_path. UAT uses another schema in the
     * same database, so it must not change that role default.
     */
    @Value("${app.db.update-role-search-path:true}")
    private boolean updateRoleSearchPath;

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
                int moved = moveTables(statement, schema);
                connection.commit();
                log.info("Application schema {} is ready. Moved {} tables out of public.", schema, moved);
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(previous);
            }
            if (updateRoleSearchPath) {
                rememberSearchPath(connection, schema);
            }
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
            log.info("Login role search_path now starts with {}.", schema);
        } catch (SQLException ex) {
            log.warn("Application tables are in {}, but the login role search_path was not updated: {}",
                    schema, ex.getMessage());
        }
    }

    static int moveTables(Statement statement, String schema) throws SQLException {
        String safeSchema = AppSchema.ident(schema);
        statement.execute("CREATE SCHEMA IF NOT EXISTS " + safeSchema);
        int moved = 0;
        for (String table : TABLES) {
            String name = AppSchema.ident(table);
            boolean inPublic = tableExists(statement, "public", name);
            boolean inApp = tableExists(statement, safeSchema, name);
            if (inPublic && inApp) {
                throw new SQLException("Table " + name + " exists in both public and " + safeSchema);
            }
            if (inPublic) {
                // Indexes and identity sequences owned by the table move with it.
                statement.execute("ALTER TABLE public." + name + " SET SCHEMA " + safeSchema);
                moved++;
            }
        }
        return moved;
    }

    private static boolean tableExists(Statement statement, String schema, String table) throws SQLException {
        String sql = "SELECT 1 FROM pg_catalog.pg_class c "
                + "JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace "
                + "WHERE n.nspname = '" + schema + "' AND c.relname = '" + table + "' "
                + "AND c.relkind IN ('r', 'p')";
        try (ResultSet rows = statement.executeQuery(sql)) {
            return rows.next();
        }
    }

    private static String quote(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Missing SQL name");
        }
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }
}
