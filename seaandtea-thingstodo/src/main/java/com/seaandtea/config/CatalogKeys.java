package com.seaandtea.config;

import java.lang.reflect.Method;
import java.util.Arrays;

public final class CatalogKeys {

    private CatalogKeys() {
    }

    public static Object of(Method method, Object... params) {
        return method.getDeclaringClass().getSimpleName() + "#" + method.getName() + Arrays.deepToString(params);
    }

    public static Object event(String slug) {
        return "ThingsToDoQueryService#event" + Arrays.deepToString(new Object[] {slug});
    }
}
