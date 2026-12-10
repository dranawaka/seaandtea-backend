package com.seaandtea.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogCacheHeadersTest {

    @Test
    void publicCataloguePathsAreCacheable() {
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/events"));
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/events/vesak"));
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/activities"));
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/things-to-do/summary"));
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/restaurants/cafe"));
        assertTrue(CatalogCacheHeaders.isPublicCatalog("/api/v1/destinations"));
        assertFalse(CatalogCacheHeaders.isPublicCatalog("/api/v1/admin/events"));
        assertFalse(CatalogCacheHeaders.isPublicCatalog("/api/v1/bookings"));
        assertFalse(CatalogCacheHeaders.isPublicCatalog(null));
    }

    @Test
    void publicResponsesStayFreshThenRevalidate() {
        String header = CatalogCacheHeaders.cacheControlValue(300);
        assertTrue(header.contains("max-age=300"));
        assertTrue(header.contains("public"));
        assertTrue(header.contains("stale-while-revalidate=1200"));
    }
}
