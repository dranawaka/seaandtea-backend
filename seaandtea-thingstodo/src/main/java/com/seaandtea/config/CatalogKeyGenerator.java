package com.seaandtea.config;

import org.springframework.cache.interceptor.KeyGenerator;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Cache keys include the method name. Spring's default key is only the arguments,
 * so event, restaurant, and destination reads were overwriting each other.
 */
public class CatalogKeyGenerator implements KeyGenerator {

    @Override
    public Object generate(Object target, Method method, Object... params) {
        return CatalogKeys.of(method, params);
    }
}
