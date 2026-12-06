package com.seaandtea.controller;

import com.seaandtea.dto.BookingCreateRequest;
import com.seaandtea.dto.BookingResponse;
import com.seaandtea.enquiry.EnquiryPlatform;
import com.seaandtea.enquiry.EnquiryRules;
import com.seaandtea.entity.Booking;
import com.seaandtea.entity.User;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.ReviewRepository;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('USER') or hasRole('GUIDE') or hasRole('ADMIN')")
public class BookingController {

    private final BookingService bookingService;
    private final EnquiryPlatform enquiries;
    private final UserRepository users;
    private final BookingRepository bookings;
    private final ReviewRepository reviews;

    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @Valid @RequestBody BookingCreateRequest request,
            Authentication authentication) {
        if (enquiries.enabled()) {
            EnquiryPlatform.EnquiryResult result = enquiries.createEnquiry(request, authentication.getName());
            HttpStatus status = result.existing() ? HttpStatus.OK : HttpStatus.CREATED;
            return ResponseEntity.status(status).body(result.booking());
        }
        BookingResponse response = bookingService.createBooking(request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<BookingResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(bookingService.listMyBookings(authentication.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponse> get(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(bookingService.getMyBooking(id, authentication.getName()));
    }

    @GetMapping("/{id}/contact")
    public Map<String, Object> contact(@PathVariable Long id, Authentication authentication) {
        return enquiries.contact(me(authentication), id);
    }

    @GetMapping("/{id}/review-eligibility")
    public Map<String, Object> reviewEligibility(@PathVariable Long id, Authentication authentication) {
        User user = me(authentication);
        Booking booking = bookings.findByIdAndTouristId(id, user.getId()).orElse(null);
        boolean reviewed = booking != null && reviews.existsByBookingId(booking.getId());
        String code = EnquiryRules.reviewBlock(booking, reviewed, EnquiryRules.todayInColombo());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eligible", code == null);
        body.put("code", code);
        return body;
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<BookingResponse> cancel(@PathVariable Long id, Authentication authentication) {
        if (enquiries.enabled()) {
            enquiries.transition(me(authentication), id, "cancel", Map.of("reasonCode", "OTHER"));
            return ResponseEntity.ok(bookingService.getMyBooking(id, authentication.getName()));
        }
        return ResponseEntity.ok(bookingService.cancelMyBooking(id, authentication.getName()));
    }

    @PostMapping("/{id}/mark-arranged")
    public Map<String, Object> markArranged(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        return act(id, "mark-arranged", body, authentication);
    }

    @PostMapping("/{id}/claim")
    public Map<String, Object> claim(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        return act(id, "claim", body, authentication);
    }

    @PostMapping("/{id}/confirm-arranged")
    public Map<String, Object> confirmArranged(@PathVariable Long id, Authentication authentication) {
        return act(id, "confirm-arranged", Map.of(), authentication);
    }

    @PostMapping("/{id}/dispute")
    public Map<String, Object> dispute(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        return act(id, "dispute", body, authentication);
    }

    @PostMapping("/{id}/complete")
    public Map<String, Object> complete(@PathVariable Long id, Authentication authentication) {
        return act(id, "complete", Map.of(), authentication);
    }

    @PostMapping("/{id}/not-proceeding")
    public Map<String, Object> notProceeding(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body, Authentication authentication) {
        return act(id, "not-proceeding", body, authentication);
    }

    private Map<String, Object> act(Long id, String action, Map<String, Object> body, Authentication authentication) {
        if (!enquiries.enabled()) {
            throw new CodedException(404, "ENQUIRIES_DISABLED", "Enquiries are off");
        }
        return enquiries.transition(me(authentication), id, action, body);
    }

    private User me(Authentication authentication) {
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
