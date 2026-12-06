package com.seaandtea.controller;

import com.seaandtea.dto.PaymentConfirmRequest;
import com.seaandtea.dto.PaymentIntentResponse;
import com.seaandtea.payment.PaymentProvider;
import com.seaandtea.payment.SiteCheckoutDisabled;
import com.seaandtea.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final ObjectProvider<PaymentService> paymentService;
    private final PaymentProvider paymentProvider;

    @GetMapping("/config")
    public ResponseEntity<Map<String, String>> config() {
        return ResponseEntity.ok(Map.of("mode", paymentProvider.id()));
    }

    @PostMapping("/intent")
    @PreAuthorize("hasRole('USER') or hasRole('GUIDE') or hasRole('ADMIN')")
    public ResponseEntity<PaymentIntentResponse> createIntent(
            @RequestParam Long bookingId,
            Authentication authentication) {
        if (!paymentProvider.collectsMoney()) {
            throw new SiteCheckoutDisabled();
        }
        return ResponseEntity.ok(paymentService.getObject().createIntent(bookingId, authentication.getName()));
    }

    @PostMapping("/confirm")
    @PreAuthorize("hasRole('USER') or hasRole('GUIDE') or hasRole('ADMIN')")
    public ResponseEntity<PaymentIntentResponse> confirm(
            @Valid @RequestBody PaymentConfirmRequest request,
            Authentication authentication) {
        if (!paymentProvider.collectsMoney()) {
            throw new SiteCheckoutDisabled();
        }
        return ResponseEntity.ok(paymentService.getObject().confirm(request, authentication.getName()));
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(HttpServletRequest request) {
        paymentProvider.handleWebhook(request);
        return ResponseEntity.ok("ok");
    }
}
