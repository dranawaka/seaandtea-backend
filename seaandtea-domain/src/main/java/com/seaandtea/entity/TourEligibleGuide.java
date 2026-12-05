package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@Entity
@Table(name = "tour_eligible_guide")
@IdClass(TourEligibleGuide.Pk.class)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TourEligibleGuide {

    @Id
    @Column(name = "tour_id")
    private Long tourId;

    @Id
    @Column(name = "guide_profile_id")
    private Long guideProfileId;

    @Column(name = "is_default")
    private boolean defaultGuide;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Pk implements Serializable {
        private Long tourId;
        private Long guideProfileId;
    }
}
