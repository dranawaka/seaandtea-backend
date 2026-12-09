package com.seaandtea.controller;

import com.seaandtea.dto.ContactMessageRequest;
import com.seaandtea.dto.ContactMessageResponse;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.service.ContactMessageSchema;
import com.seaandtea.service.ContactMessageService;
import com.seaandtea.service.SiteContactService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Contact", description = "Public website contact form")
public class ContactController {

    private final ContactMessageService contactMessageService;
    private final ContactMessageSchema contactMessageSchema;
    private final SiteContactService siteContactService;
    private final UserRepository users;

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

    @GetMapping("/contact/details")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Published contact details for the public site")
    public Map<String, Object> publicDetails() {
        return siteContactService.publicDetails();
    }

    @GetMapping("/admin/contact-details")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Contact details, including values hidden from the public site")
    public Map<String, Object> adminDetails() {
        return siteContactService.adminDetails();
    }

    @PutMapping("/admin/contact-details")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update the emails, phone numbers, and address shown on the site")
    public Map<String, Object> saveDetails(@RequestBody Map<String, Object> body, Authentication authentication) {
        return siteContactService.save(body, adminId(authentication));
    }

    private Long adminId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        return users.findByEmailIgnoreCase(authentication.getName()).map(user -> user.getId()).orElse(null);
    }
}
