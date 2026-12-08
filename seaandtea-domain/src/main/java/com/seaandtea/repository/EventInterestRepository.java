package com.seaandtea.repository;

import com.seaandtea.entity.EventInterest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EventInterestRepository extends JpaRepository<EventInterest, Long> {

    Optional<EventInterest> findByEventIdAndUserId(Long eventId, Long userId);

    long countByEventId(Long eventId);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime createdAt);

    void deleteByEventIdAndUserId(Long eventId, Long userId);
}
