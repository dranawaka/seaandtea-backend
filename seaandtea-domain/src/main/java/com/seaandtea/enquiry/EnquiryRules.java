package com.seaandtea.enquiry;

import com.seaandtea.entity.Booking;
import com.seaandtea.entity.EnquiryVocabulary.ArrangedState;
import com.seaandtea.entity.EnquiryVocabulary.BookingOrigin;
import com.seaandtea.exception.CodedException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * Legal moves for an enquiry. The stored status stays the source of truth.
 * Lapse is decided when a booking is read, not by a timer.
 */
public final class EnquiryRules {

    public static final ZoneId COLOMBO = ZoneId.of("Asia/Colombo");
    private static final Set<Booking.BookingStatus> OPEN = Set.of(
            Booking.BookingStatus.PENDING, Booking.BookingStatus.REPLIED);

    private EnquiryRules() {
    }

    public static LocalDate todayInColombo() {
        return ZonedDateTime.now(COLOMBO).toLocalDate();
    }

    public static boolean isLegacy(Booking booking) {
        return booking.getOrigin() == BookingOrigin.LEGACY || booking.getSourceChannel() == com.seaandtea.entity.EnquiryVocabulary.SourceChannel.LEGACY;
    }

    public static void lapseIfDue(Booking booking, LocalDate today) {
        if (booking == null || isLegacy(booking)) {
            return;
        }
        if (!OPEN.contains(booking.getStatus())) {
            return;
        }
        boolean silent = booking.getLastActivityAt() != null
                && booking.getLastActivityAt().isBefore(java.time.LocalDateTime.now().minusDays(30));
        boolean datePassedUnarranged = booking.getBookingDate() != null
                && booking.getBookingDate().isBefore(today)
                && (booking.getArrangedState() == null || booking.getArrangedState() == ArrangedState.NONE);
        if (silent || datePassedUnarranged) {
            booking.setStatus(Booking.BookingStatus.CANCELLED);
            booking.setClosedBy(com.seaandtea.entity.EnquiryVocabulary.ClosedBy.SYSTEM);
            booking.setClosedReasonCode("LAPSED");
            booking.setClosedAt(java.time.LocalDateTime.now());
        }
    }

    public static void staffReply(Booking booking) {
        if (booking.getStatus() != Booking.BookingStatus.PENDING) {
            return;
        }
        booking.setStatus(Booking.BookingStatus.REPLIED);
        if (booking.getFirstReplyAt() == null) {
            booking.setFirstReplyAt(java.time.LocalDateTime.now());
        }
    }

    public static void providerArrange(Booking booking) {
        requireOpenOrReplied(booking);
        booking.setStatus(Booking.BookingStatus.CONFIRMED);
        booking.setArrangedState(ArrangedState.PROPOSED_BY_PROVIDER);
        booking.setArrangedAt(java.time.LocalDateTime.now());
    }

    public static void travellerClaim(Booking booking) {
        if (booking.getStatus() != Booking.BookingStatus.REPLIED && booking.getStatus() != Booking.BookingStatus.PENDING) {
            throw illegal();
        }
        booking.setArrangedState(ArrangedState.PROPOSED_BY_TRAVELLER);
        booking.setArrangedAt(java.time.LocalDateTime.now());
    }

    public static void confirmArrangement(Booking booking) {
        ArrangedState state = booking.getArrangedState();
        if (state != ArrangedState.PROPOSED_BY_PROVIDER && state != ArrangedState.PROPOSED_BY_TRAVELLER) {
            throw illegal();
        }
        booking.setArrangedState(ArrangedState.CONFIRMED_BY_BOTH);
        booking.setArrangedConfirmedAt(java.time.LocalDateTime.now());
        booking.setStatus(Booking.BookingStatus.CONFIRMED);
    }

    public static void dispute(Booking booking) {
        if (booking.getArrangedState() != ArrangedState.PROPOSED_BY_PROVIDER) {
            throw illegal();
        }
        booking.setArrangedState(ArrangedState.DISPUTED);
    }

    public static void complete(Booking booking, LocalDate today) {
        if (booking.getStatus() != Booking.BookingStatus.CONFIRMED) {
            throw illegal();
        }
        LocalDate trip = booking.getArrangedDate() != null ? booking.getArrangedDate() : booking.getBookingDate();
        if (trip != null && trip.isAfter(today)) {
            throw new CodedException(403, "TOO_EARLY", "You can mark the trip completed on or after the trip date");
        }
        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setCompletedAt(java.time.LocalDateTime.now());
    }

    public static void notProceeding(Booking booking) {
        Booking.BookingStatus status = booking.getStatus();
        if (status == Booking.BookingStatus.CANCELLED || status == Booking.BookingStatus.DECLINED
                || status == Booking.BookingStatus.COMPLETED) {
            throw illegal();
        }
        booking.setStatus(Booking.BookingStatus.CANCELLED);
        booking.setClosedAt(java.time.LocalDateTime.now());
    }

    public static void reopen(Booking booking) {
        if (booking.getStatus() != Booking.BookingStatus.CANCELLED || !"LAPSED".equals(booking.getClosedReasonCode())) {
            return;
        }
        booking.setStatus(Booking.BookingStatus.PENDING);
        booking.setClosedAt(null);
        booking.setClosedBy(null);
        booking.setClosedReasonCode(null);
        booking.setLastActivityAt(java.time.LocalDateTime.now());
    }

    public static String reviewBlock(Booking booking, boolean alreadyReviewed, LocalDate today) {
        if (booking == null) {
            return "NOT_FOUND";
        }
        if (Boolean.TRUE.equals(booking.getSpamFlag())) {
            return "SPAM";
        }
        if (booking.getArrangedState() == ArrangedState.DISPUTED) {
            return "DISPUTED";
        }
        Booking.BookingStatus status = booking.getStatus();
        if (status != Booking.BookingStatus.CONFIRMED && status != Booking.BookingStatus.COMPLETED) {
            return "NOT_ARRANGED";
        }
        LocalDate trip = booking.getArrangedDate() != null ? booking.getArrangedDate() : booking.getBookingDate();
        if (trip != null && trip.isAfter(today)) {
            return "BEFORE_TRIP";
        }
        if (trip != null && trip.plusDays(90).isBefore(today)) {
            return "WINDOW_CLOSED";
        }
        if (alreadyReviewed) {
            return "ALREADY_REVIEWED";
        }
        return null;
    }

    private static void requireOpenOrReplied(Booking booking) {
        if (!OPEN.contains(booking.getStatus())) {
            throw illegal();
        }
    }

    private static CodedException illegal() {
        return new CodedException(409, "ILLEGAL_TRANSITION", "This enquiry changed");
    }
}
