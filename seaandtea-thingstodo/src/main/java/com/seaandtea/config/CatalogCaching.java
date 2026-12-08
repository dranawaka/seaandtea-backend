package com.seaandtea.config;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

public final class CatalogCaching {

    private CatalogCaching() {
    }

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @Cacheable(cacheNames = CatalogCacheConfig.NAME, sync = true)
    public @interface CacheCatalog {
    }

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @CacheEvict(cacheNames = CatalogCacheConfig.NAME, allEntries = true)
    public @interface EvictCatalog {
    }
}
