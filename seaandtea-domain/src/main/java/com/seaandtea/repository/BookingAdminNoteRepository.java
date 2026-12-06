package com.seaandtea.repository;

import com.seaandtea.entity.BookingAdminNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingAdminNoteRepository extends JpaRepository<BookingAdminNote, Long> {
    List<BookingAdminNote> findByBookingIdOrderByCreatedAtAsc(Long bookingId);
}
