package com.seaandtea.controller;

import com.seaandtea.enquiry.EnquiryAdminService;
import com.seaandtea.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/bookings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminBookingController {

    private final BookingService bookingService;
    private final EnquiryAdminService enquiries;

    @GetMapping
    public ResponseEntity<?> listAll(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String status) {
        if (page == null && (status == null || status.isBlank())) {
            return ResponseEntity.ok(bookingService.listAllForAdmin());
        }
        Page<Map<String, Object>> body = enquiries.page(page == null ? 0 : page, size == null ? 20 : size, status);
        return ResponseEntity.ok(body);
    }
}
