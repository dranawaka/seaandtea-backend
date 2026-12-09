package com.seaandtea.service;

import com.seaandtea.exception.CodedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContactPlainTextTest {

    @Test
    void keepsOrdinaryText() {
        assertEquals("Ada Lovelace", ContactPlainText.name("  Ada Lovelace  "));
        assertEquals("ada@example.com", ContactPlainText.email("Ada@Example.com"));
        assertEquals("A guide for Kandy", ContactPlainText.subject("A guide for Kandy"));
        assertEquals("We arrive in March.\nTwo people.", ContactPlainText.body("We arrive in March.\r\nTwo people."));
    }

    @Test
    void rejectsMarkupAndHeaderBreaks() {
        assertEquals(400, rejectName("<script>alert(1)</script>"));
        assertEquals(400, rejectBody("Hello <img src=x onerror=alert(1)>"));
        assertEquals(400, rejectBody("see javascript:alert(1)"));
        assertEquals(400, rejectBody("encoded %3Cscript%3Ealert(1)%3C/script%3E"));
        assertEquals(400, rejectSubject("Kandy\r\nBcc: attacker@example.com"));
        assertEquals(400, rejectEmail("ada@example.com\nBcc: attacker@example.com"));
    }

    private static int rejectName(String value) {
        return assertThrows(CodedException.class, () -> ContactPlainText.name(value)).getStatus();
    }

    private static int rejectEmail(String value) {
        return assertThrows(CodedException.class, () -> ContactPlainText.email(value)).getStatus();
    }

    private static int rejectSubject(String value) {
        return assertThrows(CodedException.class, () -> ContactPlainText.subject(value)).getStatus();
    }

    private static int rejectBody(String value) {
        return assertThrows(CodedException.class, () -> ContactPlainText.body(value)).getStatus();
    }
}
