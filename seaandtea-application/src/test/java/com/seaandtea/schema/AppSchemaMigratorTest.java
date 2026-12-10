package com.seaandtea.schema;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSchemaMigratorTest {

    @Test
    void moveStatementQualifiesTheAppSchemaAndDoesNotTouchChangelogTables() {
        String sql = AppSchemaMigrator.moveSql("seaandtea");
        assertTrue(sql.contains("CREATE SCHEMA IF NOT EXISTS %I"));
        assertTrue(sql.contains("'users'"));
        assertTrue(sql.contains("'contact_message'"));
        assertTrue(sql.contains("ALTER TABLE public.%I SET SCHEMA %I"));
        assertTrue(sql.contains("app_schema text := 'seaandtea'"));
        assertFalse(sql.contains("databasechangelog"));
    }
}
