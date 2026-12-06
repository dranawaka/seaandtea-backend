package com.seaandtea.repository;

import com.seaandtea.entity.ReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {
    boolean existsByBookingIdAndReminderKey(Long bookingId, String reminderKey);
}
