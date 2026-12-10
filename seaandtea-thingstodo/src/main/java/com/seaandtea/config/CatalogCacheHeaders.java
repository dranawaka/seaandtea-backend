package com.seaandtea.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.MethodParameter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.time.Duration;

@ControllerAdvice
public class CatalogCacheHeaders implements ResponseBodyAdvice<Object> {

    private final boolean enabled;
    private final long ttlSeconds;

    public CatalogCacheHeaders(
            @Value("${catalog.cache.enabled:true}") boolean enabled,
            @Value("${catalog.cache.ttl-seconds:300}") long ttlSeconds) {
        this.enabled = enabled;
        this.ttlSeconds = ttlSeconds;
    }

    static String cacheControlValue(long ttlSeconds) {
        long ttl = Math.max(ttlSeconds, 0);
        long stale = ttl == 0 ? 0 : ttl * 4;
        return CacheControl.maxAge(Duration.ofSeconds(ttl))
                .cachePublic()
                .staleWhileRevalidate(Duration.ofSeconds(stale))
                .getHeaderValue();
    }

    static boolean isPublicCatalog(String path) {
        if (path == null) {
            return false;
        }
        return path.startsWith("/api/v1/things-to-do")
                || path.startsWith("/api/v1/activities")
                || path.startsWith("/api/v1/events")
                || path.startsWith("/api/v1/restaurants")
                || path.startsWith("/api/v1/destinations");
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                   Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                   ServerHttpRequest request, ServerHttpResponse response) {
        if (!enabled || request.getMethod() != HttpMethod.GET || !isPublicCatalog(request.getURI().getPath())) {
            return body;
        }
        if (response instanceof ServletServerHttpResponse servletResponse
                && servletResponse.getServletResponse().getStatus() >= 400) {
            return body;
        }
        response.getHeaders().setCacheControl(cacheControlValue(ttlSeconds));
        return body;
    }
}
