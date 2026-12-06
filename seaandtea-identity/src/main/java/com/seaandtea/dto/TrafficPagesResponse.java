package com.seaandtea.dto;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class TrafficPagesResponse {
    String range;
    long homeViews;
    List<CountryViews> homeCountries;
    long articleViews;
    long tourViews;
    long guideViews;
    List<PageViews> articles;
    List<PageViews> tours;
    List<PageViews> guides;

    @Value
    @Builder
    public static class PageViews {
        long pageId;
        String title;
        long views;
        List<CountryViews> countries;
    }

    @Value
    @Builder
    public static class CountryViews {
        String country;
        long views;
    }
}
