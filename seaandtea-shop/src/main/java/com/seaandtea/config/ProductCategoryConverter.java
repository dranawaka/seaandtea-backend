package com.seaandtea.config;

import com.seaandtea.entity.Product.ProductCategory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/**
 * Accepts shop category slugs ({@code tea}) and enum names ({@code TEA}) on query and path values.
 */
@Component
public class ProductCategoryConverter implements Converter<String, ProductCategory> {

    @Override
    public ProductCategory convert(String source) {
        return ProductCategory.fromSlug(source);
    }
}
