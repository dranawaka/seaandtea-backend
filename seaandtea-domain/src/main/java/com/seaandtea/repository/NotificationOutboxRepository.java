package com.seaandtea.repository;

import com.seaandtea.entity.EnquiryVocabulary.OutboxStatus;
import com.seaandtea.entity.NotificationOutbox;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {
    Optional<NotificationOutbox> findByDedupeKey(String dedupeKey);

    List<NotificationOutbox> findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(OutboxStatus status, LocalDateTime before);
}
