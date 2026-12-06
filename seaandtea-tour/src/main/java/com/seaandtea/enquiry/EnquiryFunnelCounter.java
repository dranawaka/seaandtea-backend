package com.seaandtea.enquiry;

import com.seaandtea.entity.Booking;
import com.seaandtea.entity.EnquiryVocabulary.ReportStatus;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.ConversationReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EnquiryFunnelCounter implements EnquiryFunnel {

    private final BookingRepository bookings;
    private final ConversationReportRepository reports;

    @Override
    public long pending() {
        return count(Booking.BookingStatus.PENDING);
    }

    @Override
    public long replied() {
        return count(Booking.BookingStatus.REPLIED);
    }

    @Override
    public long arranged() {
        return count(Booking.BookingStatus.CONFIRMED);
    }

    @Override
    public long completed() {
        return count(Booking.BookingStatus.COMPLETED);
    }

    @Override
    public long notProceeding() {
        return count(Booking.BookingStatus.CANCELLED) + count(Booking.BookingStatus.DECLINED);
    }

    @Override
    public long openReports() {
        return reports.countByStatus(ReportStatus.OPEN);
    }

    private long count(Booking.BookingStatus status) {
        return bookings.findAll().stream().filter(booking -> booking.getStatus() == status).count();
    }
}
