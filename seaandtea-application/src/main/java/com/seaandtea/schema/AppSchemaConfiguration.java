package com.seaandtea.schema;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@Configuration
public class AppSchemaConfiguration {

    @Bean
    static BeanPostProcessor appSchemaConnectionCustomizer(Environment environment) {
        return new AppSchemaConnectionCustomizer(environment);
    }

    /**
     * Liquibase would see an empty app schema and create a second set of tables
     * while the real data is still in {@code public}. The move runs first.
     */
    @Bean
    static BeanFactoryPostProcessor liquibaseAfterAppSchema() {
        return new BeanFactoryPostProcessor() {
            @Override
            public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
                if (!beanFactory.containsBeanDefinition("liquibase")) {
                    return;
                }
                BeanDefinition definition = beanFactory.getBeanDefinition("liquibase");
                String[] existing = definition.getDependsOn();
                if (existing == null) {
                    definition.setDependsOn("appSchemaMigrator");
                    return;
                }
                if (Arrays.asList(existing).contains("appSchemaMigrator")) {
                    return;
                }
                String[] next = Arrays.copyOf(existing, existing.length + 1);
                next[existing.length] = "appSchemaMigrator";
                definition.setDependsOn(next);
            }
        };
    }
}
