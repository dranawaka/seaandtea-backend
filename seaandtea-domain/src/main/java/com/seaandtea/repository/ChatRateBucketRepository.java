package com.seaandtea.repository;

import com.seaandtea.entity.ChatRateBucket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface ChatRateBucketRepository extends JpaRepository<ChatRateBucket, Long> {
    Optional<ChatRateBucket> findByUserIdAndBucketKeyAndWindowStart(Long userId, String key, LocalDateTime windowStart);
}
