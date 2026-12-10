package com.seaandtea.contact;

import com.seaandtea.exception.CodedException;
import com.seaandtea.schema.AppSchema;
import com.seaandtea.service.ContactMessageSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PostgresContactMessageSchema implements ContactMessageSchema {

    static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS %s (
                id BIGSERIAL PRIMARY KEY,
                name VARCHAR(120) NOT NULL,
                email VARCHAR(254) NOT NULL,
                subject VARCHAR(200) NOT NULL,
                message VARCHAR(4000) NOT NULL,
                emailed BOOLEAN NOT NULL DEFAULT FALSE,
                created_at TIMESTAMP NOT NULL
            )
            """;

    static final String CREATE_INDEX = """
            CREATE INDEX IF NOT EXISTS idx_contact_message_email_created
                ON %s (email, created_at)
            """;

    private final JdbcTemplate jdbc;
    private final AppSchema appSchema;
    private volatile boolean ready;

    @Override
    public void ensure() {
        if (ready) {
            return;
        }
        synchronized (this) {
            if (ready) {
                return;
            }
            try {
                Number existing = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.tables WHERE lower(table_schema) = lower(?) AND lower(table_name) = 'contact_message'",
                        Number.class,
                        appSchema.schema());
                if (existing == null || existing.intValue() == 0) {
                    log.info("Creating contact_message table");
                    jdbc.execute(CREATE_TABLE.formatted(appSchema.qualified("contact_message")));
                    jdbc.execute(CREATE_INDEX.formatted(appSchema.qualified("contact_message")));
                }
                ready = true;
            } catch (DataAccessException ex) {
                log.error("Could not prepare the contact_message table", ex);
                throw new CodedException(
                        503,
                        "UNAVAILABLE",
                        "We could not take your message just now. Please email info@seaandtea.com.");
            }
        }
    }
}
