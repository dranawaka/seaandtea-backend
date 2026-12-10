package com.seaandtea.schema;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSchemaMigratorTest {

    @Test
    void moveCoversApplicationTablesAndLeavesTheChangelogInPublic() {
        assertTrue(AppSchemaMigrator.TABLES.contains("users"));
        assertTrue(AppSchemaMigrator.TABLES.contains("bookings"));
        assertTrue(AppSchemaMigrator.TABLES.contains("contact_message"));
        assertFalse(AppSchemaMigrator.TABLES.contains("databasechangelog"));
    }
}
