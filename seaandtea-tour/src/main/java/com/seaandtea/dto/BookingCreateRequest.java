package com.seaandtea.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class BookingCreateRequest {

    @NotNull(message = "Tour is required")
    private Long tourId;

    @NotNull(message = "Date is required")
    private LocalDate date;

    @NotNull(message = "Number of people is required")
    private Integer numberOfPeople;

    @Size(max = 1000, message = "Special requests cannot exceed 1000 characters")
    private String specialRequests;

    private Integer adults;
    private Integer children;
    private String childrenAges;
    private Boolean dateFlexible;
    private LocalDate altDate;
    @Size(max = 200)
    private String pickupLocation;
    @Size(max = 80)
    private String languagePref;
    @Size(max = 1000)
    private String message;
    @Size(max = 80)
    private String leadTravellerName;
    private String source;
    private Boolean ack;
    private String website;
    private Long eventOccurrenceId;
    private String eventSlug;
    private String eventName;
    private String eventDates;
}
