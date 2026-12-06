package com.seaandtea.enquiry;

import com.seaandtea.entity.Booking;
import com.seaandtea.entity.EnquiryVocabulary.ArrangedState;
import com.seaandtea.entity.EnquiryVocabulary.BookingOrigin;
import com.seaandtea.entity.EnquiryVocabulary.SourceChannel;
import com.seaandtea.entity.Message;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills references and attaches old messages to a general thread.
 * Safe to run more than once. It does not change message text or send mail.
 */
@Component
@RequiredArgsConstructor
public class EnquiryBackfill implements ApplicationRunner {

    private final BookingRepository bookings;
    private final MessageRepository messages;
    private final EnquiryPlatform platform;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (Booking booking : bookings.findAll()) {
            boolean dirty = false;
            if (booking.getReference() == null || booking.getReference().isBlank()) {
                booking.setReference(nextReference());
                dirty = true;
            }
            if (booking.getOrigin() == null) {
                booking.setOrigin(BookingOrigin.LEGACY);
                dirty = true;
            }
            if (booking.getSourceChannel() == null) {
                booking.setSourceChannel(SourceChannel.LEGACY);
                dirty = true;
            }
            if (booking.getArrangedState() == null) {
                booking.setArrangedState(ArrangedState.NONE);
                dirty = true;
            }
            if (dirty) {
                bookings.save(booking);
            }
        }
        for (Message message : messages.findWithoutConversation()) {
            platform.afterLegacyMessage(message);
        }
    }

    private String nextReference() {
        for (int attempt = 0; attempt < 8; attempt++) {
            String code = ReferenceCodes.next();
            if (bookings.findByReference(code).isEmpty()) {
                return code;
            }
        }
        return ReferenceCodes.next();
    }
}
