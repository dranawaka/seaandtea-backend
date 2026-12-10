package com.seaandtea.config;

import com.seaandtea.service.ThingsToDoQueryService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class CatalogKeysTest {

    private final CatalogKeyGenerator generator = new CatalogKeyGenerator();

    @Test
    void eventDetailKeyMatchesInterestEviction() throws Exception {
        Method event = ThingsToDoQueryService.class.getMethod("event", String.class);
        assertEquals(generator.generate(null, event, "vesak"), CatalogKeys.event("vesak"));
    }

    @Test
    void differentReadsDoNotShareAKey() throws Exception {
        Method event = ThingsToDoQueryService.class.getMethod("event", String.class);
        Method restaurant = ThingsToDoQueryService.class.getMethod("restaurant", String.class);
        Method destinations = ThingsToDoQueryService.class.getMethod("destinations");
        Method sitemap = ThingsToDoQueryService.class.getMethod("sitemap");
        assertNotEquals(generator.generate(null, event, "kandy"), generator.generate(null, restaurant, "kandy"));
        assertNotEquals(generator.generate(null, destinations), generator.generate(null, sitemap));
    }
}
