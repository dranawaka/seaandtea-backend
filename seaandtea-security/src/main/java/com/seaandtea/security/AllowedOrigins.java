package com.seaandtea.security;

import org.springframework.web.cors.CorsConfiguration;

import java.net.URI;
import java.util.List;

public final class AllowedOrigins {

    /** Browser origins that may call the API (CORS). */
    public static final List<String> PATTERNS = List.of(
            "http://localhost:*",
            "http://127.0.0.1:*",
            "https://www.seaandtea.com",
            "https://seaandtea.com",
            "https://*.vercel.app",
            "https://*.onrender.com"
    );

    /**
     * Origins that may receive a login token after social sign-in. Never add a shared
     * hosting wildcard here: anyone can publish a site on it and collect tokens.
     */
    private static final List<String> SIGN_IN_PATTERNS = List.of(
            "http://localhost:*",
            "http://127.0.0.1:*",
            "https://www.seaandtea.com",
            "https://seaandtea.com"
    );

    private AllowedOrigins() {
    }

    /**
     * Returns a scheme-host-port origin when social sign-in may return to it, otherwise null.
     */
    public static String normalizeOrigin(String value) {
        String origin = originOf(value);
        return origin != null && allowsSignIn(origin) ? origin : null;
    }

    /**
     * Returns the scheme-host-port origin of a bare site URL without checking the host.
     * Use it only for trusted configuration, never for request input.
     */
    public static String originOf(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.indexOf('\r') >= 0 || trimmed.indexOf('\n') >= 0) {
            return null;
        }
        final URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        if (uri.getScheme() == null || uri.getHost() == null || uri.getUserInfo() != null) {
            return null;
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return null;
        }
        if (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) {
            return null;
        }
        String scheme = uri.getScheme().toLowerCase();
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return null;
        }
        String origin = scheme + "://" + uri.getHost().toLowerCase();
        if (uri.getPort() != -1) {
            origin += ":" + uri.getPort();
        }
        return origin;
    }

    private static boolean allowsSignIn(String origin) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(SIGN_IN_PATTERNS);
        return configuration.checkOrigin(origin) != null;
    }
}
