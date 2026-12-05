package com.seaandtea.repository;

import com.seaandtea.entity.AvailabilityBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface AvailabilityBlockRepository extends JpaRepository<AvailabilityBlock, Long> {
    List<AvailabilityBlock> findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(
            Long guideId, LocalDate start, LocalDate end);
}
