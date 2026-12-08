package com.seaandtea.controller;

import com.seaandtea.enquiry.EnquiryPlatform;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class ThreadController {

    private final EnquiryPlatform enquiries;
    private final UserRepository users;

    @GetMapping("/api/v1/unread")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Long> unread(Authentication authentication) {
        return enquiries.unreadSummary(me(authentication));
    }

    @GetMapping("/api/v1/threads")
    @PreAuthorize("isAuthenticated()")
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String filter,
            Authentication authentication) {
        return enquiries.listThreads(me(authentication), scope, agencyId, filter);
    }

    @PostMapping("/api/v1/threads")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> open(@RequestBody Map<String, Object> body, Authentication authentication) {
        String type = String.valueOf(body.getOrDefault("providerType", "GUIDE"));
        Long providerId = Long.valueOf(body.get("providerId").toString());
        return enquiries.openGeneral(me(authentication), type, providerId);
    }

    @GetMapping("/api/v1/threads/{id}")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> get(@PathVariable Long id, Authentication authentication) {
        return enquiries.getThread(me(authentication), id);
    }

    @GetMapping("/api/v1/threads/{id}/messages")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<Map<String, Object>>> messages(
            @PathVariable Long id,
            @RequestParam(required = false) Long before,
            @RequestParam(required = false) Long after,
            @RequestParam(defaultValue = "50") int limit,
            HttpServletRequest request,
            Authentication authentication) {
        List<Map<String, Object>> rows = enquiries.listMessages(me(authentication), id, before, after, limit);
        String etag = etag(rows);
        String incoming = request.getHeader("If-None-Match");
        if (incoming != null && incoming.equals(etag)) {
            return ResponseEntity.status(304).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(rows);
    }

    @PostMapping("/api/v1/threads/{id}/messages")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> send(@PathVariable Long id, @RequestBody Map<String, Object> body, Authentication authentication) {
        String text = body.get("body") == null ? "" : body.get("body").toString();
        String clientId = body.get("clientMessageId") == null ? null : body.get("clientMessageId").toString();
        boolean confirm = Boolean.TRUE.equals(body.get("confirmSend"));
        return enquiries.send(me(authentication), id, text, clientId, confirm, eventContext(body.get("payload")));
    }

    @PostMapping("/api/v1/threads/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> read(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        Long last = body == null || body.get("lastMessageId") == null ? null : Long.valueOf(body.get("lastMessageId").toString());
        enquiries.markRead(me(authentication), id, last);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/threads/{id}/report")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> report(@PathVariable Long id, @RequestBody Map<String, Object> body, Authentication authentication) {
        Long messageId = body.get("messageId") == null ? null : Long.valueOf(body.get("messageId").toString());
        return enquiries.report(me(authentication), id, String.valueOf(body.get("type")),
                body.get("description") == null ? null : body.get("description").toString(), messageId);
    }

    @PostMapping("/api/v1/threads/{id}/block")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> block(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        boolean on = body == null || body.get("on") == null || Boolean.parseBoolean(body.get("on").toString());
        enquiries.block(me(authentication), id, on);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/threads/{id}/assign")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> assign(@PathVariable Long id, @RequestBody Map<String, Object> body, Authentication authentication) {
        Long assignee = body.get("assigneeId") == null ? null : Long.valueOf(body.get("assigneeId").toString());
        return enquiries.assign(me(authentication), id, assignee);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> eventContext(Object payload) {
        if (!(payload instanceof Map<?, ?> map) || !(map.get("context") instanceof Map<?, ?> context)) {
            return null;
        }
        if (!"EVENT".equals(String.valueOf(context.get("type")))) {
            return null;
        }
        Map<String, Object> safe = new java.util.LinkedHashMap<>();
        Map<String, Object> stored = new java.util.LinkedHashMap<>();
        stored.put("type", "EVENT");
        if (context.get("slug") != null) stored.put("slug", context.get("slug").toString());
        if (context.get("occurrenceId") != null) stored.put("occurrenceId", context.get("occurrenceId"));
        safe.put("context", stored);
        return safe;
    }

    private User me(Authentication authentication) {
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static String etag(List<Map<String, Object>> rows) {
        Object last = rows.isEmpty() ? "0" : rows.get(rows.size() - 1).get("id");
        return "\"" + last + "-" + rows.size() + "\"";
    }
}
