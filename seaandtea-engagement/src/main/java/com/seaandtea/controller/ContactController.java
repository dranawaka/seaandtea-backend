package com.seaandtea.controller;

import com.seaandtea.dto.ContactMessageRequest;
import com.seaandtea.dto.ContactMessageResponse;
import com.seaandtea.service.ContactMessageSchema;
import com.seaandtea.service.ContactMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Contact", description = "Public website contact form")
public class ContactController {

    private final ContactMessageService contactMessageService;
    private final ContactMessageSchema contactMessageSchema;

    @PostMapping("/contact")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Send a message from the public contact form")
    public ResponseEntity<ContactMessageResponse> send(@Valid @RequestBody ContactMessageRequest request) {
        contactMessageSchema.ensure();
        return ResponseEntity.status(HttpStatus.CREATED).body(contactMessageService.submit(request));
    }

    @GetMapping("/admin/contact-messages")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List recent website contact messages")
    public List<ContactMessageResponse> list() {
        contactMessageSchema.ensure();
        return contactMessageService.latest();
    }
}
