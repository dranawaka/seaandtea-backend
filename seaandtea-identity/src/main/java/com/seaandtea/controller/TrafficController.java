package com.seaandtea.controller;

import com.seaandtea.dto.TrafficPresenceRequest;
import com.seaandtea.dto.TrafficViewRequest;
import com.seaandtea.service.TrafficService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/traffic")
@RequiredArgsConstructor
@Tag(name = "Traffic", description = "Anonymous page views and live presence")
public class TrafficController {

    private final TrafficService trafficService;

    @PostMapping("/view")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Count a tour or guide page view")
    public ResponseEntity<Void> view(@Valid @RequestBody TrafficViewRequest body, HttpServletRequest request) {
        trafficService.recordView(body, request.getHeader("x-vercel-ip-country"));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/presence")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Update the page a visitor currently has open")
    public ResponseEntity<Void> presence(@Valid @RequestBody TrafficPresenceRequest body, HttpServletRequest request) {
        trafficService.recordPresence(
                body,
                request.getHeader("x-vercel-ip-country"),
                request.getHeader("x-vercel-ip-city"),
                TrafficService.clientIp(
                        request.getHeader("x-vercel-forwarded-for"),
                        request.getHeader("x-real-ip"),
                        request.getHeader("x-forwarded-for"),
                        request.getRemoteAddr()));
        return ResponseEntity.noContent().build();
    }
}
