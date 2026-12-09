package com.seaandtea.service;

import com.seaandtea.dto.ContactMessageRequest;
import com.seaandtea.dto.ContactMessageResponse;
import com.seaandtea.entity.ContactMessage;
import com.seaandtea.exception.CodedException;
import com.seaandtea.repository.ContactMessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactMessageServiceTest {

    @Mock
    private ContactMessageRepository repository;

    @Mock
    private ContactMailer mailer;

    @InjectMocks
    private ContactMessageService service;

    @Test
    void storesTheMessageAndMarksItEmailed() {
        when(repository.countByEmailAndCreatedAtAfter(any(), any())).thenReturn(0L);
        when(repository.save(any())).thenAnswer(invocation -> {
            ContactMessage message = invocation.getArgument(0);
            if (message.getId() == null) {
                message.setId(8L);
            }
            return message;
        });
        when(mailer.send(any())).thenReturn(true);

        ContactMessageResponse saved = service.submit(request());

        assertEquals(8L, saved.getId());
        assertEquals("ada@example.com", saved.getEmail());
        assertTrue(saved.isEmailed());
        ArgumentCaptor<ContactMessage> captor = ArgumentCaptor.forClass(ContactMessage.class);
        verify(repository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertTrue(captor.getAllValues().get(1).isEmailed());
    }

    @Test
    void keepsTheMessageWhenMailIsNotConfigured() {
        when(repository.countByEmailAndCreatedAtAfter(any(), any())).thenReturn(0L);
        when(repository.save(any())).thenAnswer(invocation -> {
            ContactMessage message = invocation.getArgument(0);
            message.setId(3L);
            return message;
        });
        when(mailer.send(any())).thenReturn(false);

        ContactMessageResponse saved = service.submit(request());

        assertFalse(saved.isEmailed());
        assertEquals("Need a guide for Kandy", saved.getMessage());
    }

    @Test
    void rejectsAMessageThatContainsAScript() {
        ContactMessageRequest script = request();
        script.setMessage("<script>alert(1)</script>");

        CodedException error = assertThrows(CodedException.class, () -> service.submit(script));

        assertEquals(400, error.getStatus());
        assertEquals("INVALID_INPUT", error.getCode());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsABurstFromTheSameAddress() {
        when(repository.countByEmailAndCreatedAtAfter(any(), any())).thenReturn(5L);

        CodedException error = assertThrows(CodedException.class, () -> service.submit(request()));

        assertEquals(429, error.getStatus());
        assertEquals("RATE_LIMIT", error.getCode());
        verify(repository, never()).save(any());
    }

    private static ContactMessageRequest request() {
        ContactMessageRequest request = new ContactMessageRequest();
        request.setName("  Ada  ");
        request.setEmail("Ada@Example.com");
        request.setSubject("Kandy");
        request.setMessage("  Need a guide for Kandy  ");
        return request;
    }
}
