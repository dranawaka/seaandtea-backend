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
    @Cacheable(cacheNames = CatalogCacheConfig.NAME, keyGenerator = "catalogKeyGenerator", sync = true)
    public @interface CacheCatalog {
    }

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @Cacheable(cacheNames = CatalogCacheConfig.SOURCE, keyGenerator = "catalogKeyGenerator", sync = true)
    public @interface CacheCatalogSource {
    }

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @CacheEvict(cacheNames = {CatalogCacheConfig.NAME, CatalogCacheConfig.SOURCE}, allEntries = true)
    public @interface EvictCatalog {
    }
}
