package com.seaandtea.service;

import com.seaandtea.dto.ContactMessageRequest;
import com.seaandtea.dto.ContactMessageResponse;
import com.seaandtea.entity.ContactMessage;
import com.seaandtea.exception.CodedException;
import com.seaandtea.repository.ContactMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ContactMessageService {

    static final int HOURLY_LIMIT = 5;

    private final ContactMessageRepository repository;
    private final ContactMailer mailer;

    @Transactional
    public ContactMessageResponse submit(ContactMessageRequest request) {
        String name = ContactPlainText.name(request.getName());
        String email = ContactPlainText.email(request.getEmail());
        String subject = ContactPlainText.subject(request.getSubject());
        String body = ContactPlainText.body(request.getMessage());
        LocalDateTime since = LocalDateTime.now().minusHours(1);
        if (repository.countByEmailAndCreatedAtAfter(email, since) >= HOURLY_LIMIT) {
            throw new CodedException(
                    429,
                    "RATE_LIMIT",
                    "Too many messages from this email. Try again in an hour, or write to info@seaandtea.com.");
        }

        ContactMessage message = repository.save(ContactMessage.builder()
                .name(name)
                .email(email)
                .subject(subject)
                .message(body)
                .emailed(false)
                .build());

        boolean sent = false;
        try {
            sent = mailer.send(message);
        } catch (RuntimeException ex) {
            log.error("Contact mail failed for message {}", message.getId(), ex);
        }
        if (sent) {
            message.setEmailed(true);
            message = repository.save(message);
        } else {
            log.warn("Contact message {} is saved. Email to the inbox was not sent.", message.getId());
        }
        return toResponse(message);
    }

    @Transactional(readOnly = true)
    public List<ContactMessageResponse> latest() {
        return repository.findTop100ByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    private ContactMessageResponse toResponse(ContactMessage message) {
        return ContactMessageResponse.builder()
                .id(message.getId())
                .name(message.getName())
                .email(message.getEmail())
                .subject(message.getSubject())
                .message(message.getMessage())
                .createdAt(message.getCreatedAt())
                .emailed(message.isEmailed())
                .build();
    }
}
