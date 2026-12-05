package com.seaandtea.repository;

import com.seaandtea.entity.BookingSplit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BookingSplitRepository extends JpaRepository<BookingSplit, Long> {
    Optional<BookingSplit> findFirstByBookingIdOrderByVersionDesc(Long bookingId);
    List<BookingSplit> findByGuideProfileId(Long guideProfileId);
    List<BookingSplit> findByAgencyId(Long agencyId);
}
