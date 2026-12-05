package com.seaandtea.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TourItineraryDay {
    private Integer day;
    private String title;
    private String description;
    private String notes;
    private List<String> places;
}
