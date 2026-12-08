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
 * Short-lived cache for public catalogue reads.
 * The advisor sits outside the transaction advisor so a hit does not open a
 * database connection, and an eviction runs only after a write has committed.
 */
@Configuration
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
@ConditionalOnProperty(prefix = "catalog.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CatalogCacheConfig {

    public static final String NAME = "catalog";

    @Bean
    public CacheManager cacheManager(
            @Value("${catalog.cache.ttl-seconds:60}") long ttlSeconds,
            @Value("${catalog.cache.maximum-size:500}") long maximumSize) {
        CaffeineCacheManager manager = new CaffeineCacheManager(NAME);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(Math.max(ttlSeconds, 1)))
                .maximumSize(Math.max(maximumSize, 1)));
        return manager;
    }
}
