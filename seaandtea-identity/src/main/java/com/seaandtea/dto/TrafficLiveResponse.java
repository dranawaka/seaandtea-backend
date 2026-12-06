package com.seaandtea.dto;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class TrafficLiveResponse {
    long activeVisitors;
    List<Visitor> visitors;
    List<CountryCount> countries;

    @Value
    @Builder
    public static class Visitor {
        String path;
        String pageType;
        Long pageId;
        String title;
        String country;
        String city;
        String lastSeen;
    }

    @Value
    @Builder
    public static class CountryCount {
        String country;
        long visitors;
    }
}
