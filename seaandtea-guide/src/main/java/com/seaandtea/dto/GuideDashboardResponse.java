package com.seaandtea.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GuideDashboardResponse {

    private GuideProfileResponse profile;
    private Integer totalTours;
    private Integer activeTours;
    private Integer totalBookings;
    private Integer thisMonthBookings;
    private BigDecimal totalRevenue;
    private BigDecimal averageRating;
    private Integer totalReviews;
    private Integer requestsToAnswer;
    private Integer next7DaysBookings;
    private BigDecimal recordedEarningsThisMonth;
    private Integer medianResponseHours;
    private Integer profileCompleteness;
    private Listing listing;
    private AgencySummary agency;
    @Builder.Default
    private List<String> attention = new ArrayList<>();
    @Builder.Default
    private List<String> warnings = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Listing {
        private String status;
        private String feeStatus;
        private BigDecimal feeAmount;
        private String feeCurrency;
        private String licenceStatus;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgencySummary {
        private Long id;
        private String slug;
        private String name;
        private String status;
        private String role;
    }
}
