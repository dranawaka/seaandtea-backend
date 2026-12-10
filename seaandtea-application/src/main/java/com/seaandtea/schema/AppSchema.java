package com.seaandtea.schema;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Postgres schema that holds application tables. Supabase keeps its own objects in
 * {@code public}; this name keeps the app out of that schema.
 */
@Component("appSchema")
public class AppSchema {

    static final String IDENTIFIER = "[A-Za-z_][A-Za-z0-9_]*";

    private final String schema;

    public AppSchema(@Value("${app.db.schema:seaandtea}") String schema) {
        this.schema = ident(schema);
    }

    public String schema() {
        return schema;
    }

    /** Schema-qualified table name for native SQL and DDL. */
    public String qualified(String table) {
        return schema + "." + ident(table);
    }

    static String ident(String name) {
        if (name == null || !name.matches(IDENTIFIER)) {
            throw new IllegalArgumentException("Refusing SQL identifier: " + name);
        }
        return name;
    }
}
