package com.seaandtea.enquiry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContactDetectorTest {

    @Test
    void flagsContactAndScamWording() {
        assertTrue(ContactDetector.flags("0771234567").contains(ContactDetector.PHONE));
        assertTrue(ContactDetector.flags("+94 77 123 4567").contains(ContactDetector.PHONE));
        assertTrue(ContactDetector.flags("077-123-4567").contains(ContactDetector.PHONE));
        assertTrue(ContactDetector.flags("name@example.test").contains(ContactDetector.EMAIL));
        assertTrue(ContactDetector.flags("name at example dot test").contains(ContactDetector.EMAIL));
        assertTrue(ContactDetector.flags("https://example.test").contains(ContactDetector.LINK));
        assertTrue(ContactDetector.flags("wa.me/94771234567").contains(ContactDetector.LINK));
        assertTrue(ContactDetector.flags("ping @somehandle").contains(ContactDetector.HANDLE));
        assertTrue(ContactDetector.flags("send it by western union").contains(ContactDetector.SCAM_WORD));
    }

    @Test
    void ignoresReferencesDatesPricesAndFlightNumbers() {
        assertFalse(has("SAT-7K3M9Q"));
        assertFalse(has("14 Jan 2027"));
        assertFalse(has("USD 85"));
        assertFalse(has("2 adults, 1 child"));
        assertFalse(has("UL 504"));
    }

    private static boolean has(String text) {
        List<String> flags = ContactDetector.flags(text);
        return flags.contains(ContactDetector.PHONE)
                || flags.contains(ContactDetector.EMAIL)
                || flags.contains(ContactDetector.LINK);
    }
}
