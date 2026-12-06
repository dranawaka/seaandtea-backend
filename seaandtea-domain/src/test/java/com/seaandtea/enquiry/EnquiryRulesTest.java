package com.seaandtea.enquiry;

import com.seaandtea.entity.Booking;
import com.seaandtea.entity.EnquiryVocabulary.ArrangedState;
import com.seaandtea.entity.EnquiryVocabulary.BookingOrigin;
import com.seaandtea.exception.CodedException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EnquiryRulesTest {

    @Test
    void staffReplySetsRepliedOnce() {
        Booking booking = pending();
        EnquiryRules.staffReply(booking);
        assertEquals(Booking.BookingStatus.REPLIED, booking.getStatus());
        LocalDateTime first = booking.getFirstReplyAt();
        EnquiryRules.staffReply(booking);
        assertEquals(first, booking.getFirstReplyAt());
        assertEquals(Booking.BookingStatus.REPLIED, booking.getStatus());
    }

    @Test
    void providerArrangeThenTravellerConfirm() {
        Booking booking = pending();
        EnquiryRules.providerArrange(booking);
        assertEquals(Booking.BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(ArrangedState.PROPOSED_BY_PROVIDER, booking.getArrangedState());
        EnquiryRules.confirmArrangement(booking);
        assertEquals(ArrangedState.CONFIRMED_BY_BOTH, booking.getArrangedState());
    }

    @Test
    void travellerClaimDoesNotConfirmUntilProviderAgrees() {
        Booking booking = pending();
        booking.setStatus(Booking.BookingStatus.REPLIED);
        EnquiryRules.travellerClaim(booking);
        assertEquals(Booking.BookingStatus.REPLIED, booking.getStatus());
        assertEquals(ArrangedState.PROPOSED_BY_TRAVELLER, booking.getArrangedState());
        EnquiryRules.confirmArrangement(booking);
        assertEquals(Booking.BookingStatus.CONFIRMED, booking.getStatus());
    }

    @Test
    void disputeAndReopen() {
        Booking booking = pending();
        EnquiryRules.providerArrange(booking);
        EnquiryRules.dispute(booking);
        assertEquals(ArrangedState.DISPUTED, booking.getArrangedState());
        assertEquals("DISPUTED", EnquiryRules.reviewBlock(booking, false, LocalDate.now()));

        Booking lapsed = pending();
        lapsed.setStatus(Booking.BookingStatus.CANCELLED);
        lapsed.setClosedReasonCode("LAPSED");
        EnquiryRules.reopen(lapsed);
        assertEquals(Booking.BookingStatus.PENDING, lapsed.getStatus());
        assertNull(lapsed.getClosedReasonCode());
    }

    @Test
    void legacyPendingDoesNotLapse() {
        Booking booking = pending();
        booking.setOrigin(BookingOrigin.LEGACY);
        booking.setBookingDate(LocalDate.now().minusDays(10));
        EnquiryRules.lapseIfDue(booking, LocalDate.now());
        assertEquals(Booking.BookingStatus.PENDING, booking.getStatus());
    }

    @Test
    void completeBeforeTripDateIsRejected() {
        Booking booking = pending();
        EnquiryRules.providerArrange(booking);
        booking.setBookingDate(LocalDate.now().plusDays(2));
        CodedException error = assertThrows(CodedException.class, () -> EnquiryRules.complete(booking, LocalDate.now()));
        assertEquals(403, error.getStatus());
    }

    private static Booking pending() {
        return Booking.builder()
                .status(Booking.BookingStatus.PENDING)
                .origin(BookingOrigin.SITE)
                .arrangedState(ArrangedState.NONE)
                .bookingDate(LocalDate.now())
                .build();
    }
}
