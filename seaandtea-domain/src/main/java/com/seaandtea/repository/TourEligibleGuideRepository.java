package com.seaandtea.repository;

import com.seaandtea.entity.TourEligibleGuide;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TourEligibleGuideRepository extends JpaRepository<TourEligibleGuide, TourEligibleGuide.Pk> {
    List<TourEligibleGuide> findByTourId(Long tourId);
    void deleteByTourId(Long tourId);
}
