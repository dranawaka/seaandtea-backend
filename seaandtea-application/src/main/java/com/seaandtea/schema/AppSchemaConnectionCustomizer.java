package com.seaandtea.schema;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.env.Environment;

/**
 * Sets the search path before Hikari opens any connection. Hibernate still qualifies
 * table names with {@code hibernate.default_schema}; this covers native SQL on a direct
 * Postgres session. The transaction pooler can reset it, which is why startup also
 * stores the path on the login role.
 */
public class AppSchemaConnectionCustomizer implements BeanPostProcessor {

    private final String schema;

    public AppSchemaConnectionCustomizer(Environment environment) {
        this.schema = AppSchema.ident(environment.getProperty("app.db.schema", "seaandtea"));
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof HikariDataSource hikari && isPostgres(hikari) && hikari.getConnectionInitSql() == null) {
            hikari.setConnectionInitSql("SET search_path TO " + schema + ", public");
        }
        return bean;
    }

    private static boolean isPostgres(HikariDataSource hikari) {
        String url = hikari.getJdbcUrl();
        return url != null && url.startsWith("jdbc:postgresql:");
    }
}
