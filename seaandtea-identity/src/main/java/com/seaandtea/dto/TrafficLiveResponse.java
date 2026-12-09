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
    List<IpCount> ips;

    @Value
    @Builder
    public static class Visitor {
        String path;
        String pageType;
        Long pageId;
        String title;
        String country;
        String city;
        String ip;
        String lastSeen;
    }

    @Value
    @Builder
    public static class IpCount {
        String ip;
        long visitors;
        String country;
        String city;
    }

    @Value
    @Builder
    public static class CountryCount {
        String country;
        long visitors;
    }
}
