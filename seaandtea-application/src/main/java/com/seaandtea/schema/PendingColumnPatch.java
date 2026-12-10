package com.seaandtea.schema;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Liquibase stays off in production unless LIQUIBASE_ENABLED=true, so a deploy
 * that expects a new column would fail every write until that flag is turned on.
 * These alters are idempotent and match the changesets in 020 and 021.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PendingColumnPatch implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final AppSchema appSchema;

    @Override
    public void run(ApplicationArguments args) {
        addColumnIfMissing("users", "location", "VARCHAR(255)");
        addColumnIfMissing("guides", "national_id", "VARCHAR(32)");
        addColumnIfMissing("guides", "licence_number", "VARCHAR(64)");
        addColumnIfMissing("traffic_presence", "ip_address", "VARCHAR(45)");
    }

    private void addColumnIfMissing(String table, String column, String definition) {
        Number columns = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE lower(table_schema) = lower(?) AND lower(table_name) = ? AND lower(column_name) = ?",
                Number.class,
                appSchema.schema(),
                table,
                column);
        if (columns != null && columns.intValue() > 0) {
            return;
        }
        Number tables = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE lower(table_schema) = lower(?) AND lower(table_name) = ?",
                Number.class,
                appSchema.schema(),
                table);
        if (tables == null || tables.intValue() == 0) {
            return;
        }
        log.info("Adding column {}.{}", table, column);
        jdbc.execute("ALTER TABLE " + appSchema.qualified(table) + " ADD COLUMN IF NOT EXISTS " + column + " " + definition);
    }
}
