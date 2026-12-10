package com.seaandtea.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.Duration;

/**
 * Cache for public catalogue reads. Responses stay for the configured TTL.
 * The published rows live in a separate small cache so search filters do not
 * reload the tables. The advisor sits outside the transaction advisor so a hit
 * does not open a database connection, and an eviction runs only after a write
 * has committed.
 */
@Configuration
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
@ConditionalOnProperty(prefix = "catalog.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CatalogCacheConfig {

    public static final String NAME = "catalog";
    public static final String SOURCE = "catalog-source";

    @Bean
    public CatalogKeyGenerator catalogKeyGenerator() {
        return new CatalogKeyGenerator();
    }

    @Bean
    public CacheManager cacheManager(
            @Value("${catalog.cache.ttl-seconds:300}") long ttlSeconds,
            @Value("${catalog.cache.maximum-size:500}") long maximumSize) {
        long ttl = Math.max(ttlSeconds, 1);
        CaffeineCacheManager manager = new CaffeineCacheManager(NAME, SOURCE);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(ttl))
                .maximumSize(Math.max(maximumSize, 1)));
        manager.registerCustomCache(SOURCE, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(ttl))
                .maximumSize(8)
                .build());
        return manager;
    }
}
