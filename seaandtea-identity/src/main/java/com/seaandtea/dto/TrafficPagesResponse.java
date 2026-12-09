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
    List<Long> homeSeries;
    List<Long> articleSeries;
    List<Long> tourSeries;
    List<Long> guideSeries;
    Long previousHomeViews;
    Long previousArticleViews;
    Long previousTourViews;
    Long previousGuideViews;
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
        List<Long> series;
    }

    @Value
    @Builder
    public static class CountryViews {
        String country;
        long views;
    }
}
