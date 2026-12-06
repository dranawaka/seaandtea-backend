package com.seaandtea.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/config")
public class PublicConfigController {

    @Value("${enquiries.enabled:true}")
    private boolean enquiriesEnabled;

    @Value("${payments.mode:OFFSITE}")
    private String paymentsMode;

    @Value("${chat.polling-enabled:true}")
    private boolean chatPollingEnabled;

    @GetMapping("/public")
    public ResponseEntity<Map<String, Object>> publicConfig() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enquiriesEnabled", enquiriesEnabled);
        body.put("paymentsMode", paymentsMode == null ? "OFFSITE" : paymentsMode);
        body.put("disclaimerVersion", 1);
        body.put("chatPollingEnabled", chatPollingEnabled);
        return ResponseEntity.ok(body);
    }
}
