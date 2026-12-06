package com.seaandtea.controller;

import com.seaandtea.enquiry.EnquiryAdminService;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminEnquiryController {

    private final EnquiryAdminService admin;
    private final UserRepository users;

    @GetMapping("/enquiries")
    public Page<Map<String, Object>> enquiries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        return admin.page(page, size, status);
    }

    @GetMapping("/enquiries/{id}")
    public Map<String, Object> enquiry(@PathVariable Long id) {
        return admin.detail(id);
    }

    @PostMapping("/enquiries/{id}/notes")
    public Map<String, Object> note(@PathVariable Long id, @RequestBody Map<String, String> body, Authentication authentication) {
        return admin.addNote(me(authentication), id, body.get("body"));
    }

    @PostMapping("/enquiries/{id}/spam")
    public Map<String, Object> spam(@PathVariable Long id, Authentication authentication) {
        return admin.spam(me(authentication), id);
    }

    @PostMapping("/enquiries/{id}/override")
    public Map<String, Object> override(@PathVariable Long id, @RequestBody Map<String, String> body, Authentication authentication) {
        return admin.override(me(authentication), id, body.get("status"), body.get("reason"));
    }

    @GetMapping("/reports")
    public List<Map<String, Object>> reports() {
        return admin.reports();
    }

    @GetMapping("/reports/{id}")
    public Map<String, Object> report(@PathVariable Long id) {
        return admin.report(id);
    }

    @PostMapping("/reports/{id}/thread")
    public List<Map<String, Object>> thread(@PathVariable Long id, @RequestBody Map<String, String> body, Authentication authentication) {
        return admin.loadThread(me(authentication), id, body.get("reason"));
    }

    @GetMapping("/settings/{key}")
    public Map<String, String> setting(@PathVariable String key) {
        return Map.of("key", key, "value", admin.setting(key));
    }

    @PutMapping("/settings/{key}")
    public Map<String, String> putSetting(@PathVariable String key, @RequestBody Map<String, String> body, Authentication authentication) {
        admin.putSetting(me(authentication), key, body.get("value"));
        return Map.of("key", key, "value", body.get("value") == null ? "" : body.get("value"));
    }

    private User me(Authentication authentication) {
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
