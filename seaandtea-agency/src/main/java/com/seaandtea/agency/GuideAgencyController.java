package com.seaandtea.agency;

import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AccountMode;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.User;
import com.seaandtea.repository.GuideRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class GuideAgencyController {

    private final CurrentUser currentUser;
    private final AgencyAccessService access;
    private final GuideRepository guides;
    private final GuideDeskService guideDesk;
    private final AgencyDeskService agencies;
    private final AdminAgencyQueueService queue;

    @GetMapping("/api/v1/me/context")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> context(Authentication authentication) {
        try {
            User user = currentUser.require(authentication);
            boolean hasGuide = guides.findByUserId(user.getId()).isPresent();
            AgencyMember membership = access.activeMembership(user).orElse(null);
            AccountMode mode = access.mode(user, hasGuide);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("userId", user.getId());
            body.put("role", user.getRole().name());
            body.put("mode", mode.name());
            guides.findByUserId(user.getId()).ifPresent(guide -> body.put("guideProfile", Map.of(
                    "id", guide.getId(),
                    "verificationStatus", guide.getVerificationStatus().name(),
                    "isAvailable", Boolean.TRUE.equals(guide.getIsAvailable())
            )));
            if (membership != null && membership.getAgency() != null) {
                body.put("agency", Map.of(
                        "id", membership.getAgency().getId(),
                        "slug", membership.getAgency().getSlug(),
                        "name", membership.getAgency().getName(),
                        "status", membership.getAgency().getStatus().name(),
                        "role", membership.getRole().name()
                ));
            }
            body.put("permissions", access.permissions(user, membership));
            body.put("pendingInvites", java.util.List.of());
            return body;
        } catch (RuntimeException ex) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("mode", "UNKNOWN");
            fallback.put("permissions", java.util.List.of());
            fallback.put("warnings", java.util.List.of("Account context is unavailable"));
            return fallback;
        }
    }

    @GetMapping("/api/v1/guides/me/bookings")
    @PreAuthorize("isAuthenticated()")
    public Object bookings(Authentication authentication,
                           @RequestParam(required = false) String status,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) String q) {
        return guideDesk.myBookings(currentUser.require(authentication), status, from, to, q);
    }

    @GetMapping("/api/v1/bookings/{id}/manage")
    @PreAuthorize("isAuthenticated()")
    public Object manage(Authentication authentication, @PathVariable Long id) {
        return guideDesk.manage(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/bookings/{id}/confirm")
    @PreAuthorize("isAuthenticated()")
    public Object confirm(Authentication authentication, @PathVariable Long id) {
        return guideDesk.confirm(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/bookings/{id}/decline")
    @PreAuthorize("isAuthenticated()")
    public Object decline(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return guideDesk.decline(currentUser.require(authentication), id, body.get("reason"));
    }

    @PostMapping("/api/v1/bookings/{id}/complete")
    @PreAuthorize("isAuthenticated()")
    public Object complete(Authentication authentication, @PathVariable Long id) {
        return guideDesk.complete(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/bookings/{id}/mark-paid")
    @PreAuthorize("isAuthenticated()")
    public Object markPaid(Authentication authentication, @PathVariable Long id) {
        return guideDesk.markPaid(currentUser.require(authentication), id);
    }

    @GetMapping("/api/v1/guides/me/calendar")
    @PreAuthorize("isAuthenticated()")
    public Object calendar(Authentication authentication,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return guideDesk.calendar(currentUser.require(authentication), from, to);
    }

    @PostMapping("/api/v1/guides/me/availability-blocks")
    @PreAuthorize("isAuthenticated()")
    public Object addBlock(Authentication authentication, @RequestBody Map<String, String> body) {
        return guideDesk.addBlock(currentUser.require(authentication),
                date(body.get("startDate")), date(body.get("endDate")),
                time(body.get("startTime")), time(body.get("endTime")),
                body.get("type"), body.get("note"));
    }

    @DeleteMapping("/api/v1/guides/me/availability-blocks/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deleteBlock(Authentication authentication, @PathVariable Long id) {
        guideDesk.deleteBlock(currentUser.require(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/guides/me/earnings")
    @PreAuthorize("isAuthenticated()")
    public Object earnings(Authentication authentication) {
        return guideDesk.earnings(currentUser.require(authentication), null, null);
    }

    @GetMapping("/api/v1/guides/me/reviews")
    @PreAuthorize("isAuthenticated()")
    public Object reviews(Authentication authentication) {
        return guideDesk.myReviews(currentUser.require(authentication));
    }

    @GetMapping("/api/v1/guides/my-profile/licences")
    @PreAuthorize("isAuthenticated()")
    public Object licences(Authentication authentication) {
        return guideDesk.myLicences(currentUser.require(authentication));
    }

    @PostMapping("/api/v1/guides/my-profile/licences")
    @PreAuthorize("isAuthenticated()")
    public Object addLicence(Authentication authentication,
                             @RequestParam String category,
                             @RequestParam(required = false) String licenceNumber,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresOn,
                             @RequestParam(defaultValue = "false") boolean showNumberPublicly,
                             @RequestParam(required = false) MultipartFile file) {
        var saved = guideDesk.addLicence(currentUser.require(authentication), category, licenceNumber, expiresOn, showNumberPublicly, file);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", saved.getId());
        row.put("category", saved.getCategory() == null ? null : saved.getCategory().name());
        row.put("status", saved.getStatus() == null ? null : saved.getStatus().name());
        row.put("licenceNumber", saved.getLicenceNumber());
        return row;
    }

    @DeleteMapping("/api/v1/guides/my-profile/licences/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deleteLicence(Authentication authentication, @PathVariable Long id) {
        guideDesk.deleteLicence(currentUser.require(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/api/v1/guides/my-profile/public-contact")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> publicContact(Authentication authentication, @RequestBody Map<String, String> body) {
        Guide guide = guideDesk.updatePublicContact(currentUser.require(authentication),
                body.get("publicPhone"), body.get("publicPhoneSecondary"), body.get("publicEmail"),
                body.get("website"), body.get("address"), body.get("companyName"));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", guide.getId());
        row.put("publicPhone", guide.getPublicPhone());
        row.put("publicEmail", guide.getPublicEmail());
        row.put("website", guide.getWebsite());
        row.put("address", guide.getAddress());
        row.put("companyName", guide.getCompanyName());
        return row;
    }

    @PostMapping("/api/v1/agencies")
    @PreAuthorize("isAuthenticated()")
    public Object createAgency(Authentication authentication, @RequestBody Map<String, String> body) {
        return agencies.create(currentUser.require(authentication), body.get("name"), body.get("slug"), body.get("kind"));
    }

    @GetMapping("/api/v1/agencies/mine")
    @PreAuthorize("isAuthenticated()")
    public Object mine(Authentication authentication) {
        User user = currentUser.require(authentication);
        return access.activeMembership(user).map(AgencyMember::getAgency).orElse(null);
    }

    @PutMapping("/api/v1/agencies/{id}")
    @PreAuthorize("isAuthenticated()")
    public Object updateAgency(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        return agencies.update(currentUser.require(authentication), id, body);
    }

    @PostMapping("/api/v1/agencies/{id}/submit")
    @PreAuthorize("isAuthenticated()")
    public Object submit(Authentication authentication, @PathVariable Long id) {
        return agencies.submit(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/agencies/{id}/leave")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> leave(Authentication authentication, @PathVariable Long id) {
        agencies.leave(currentUser.require(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/agencies/{id}/transfer-ownership")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> transfer(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Long> body) {
        agencies.transfer(currentUser.require(authentication), id, body.get("toMemberId"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/agencies/{id}/members")
    @PreAuthorize("isAuthenticated()")
    public Object members(Authentication authentication, @PathVariable Long id) {
        return agencies.listMembers(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/agencies/{id}/invites")
    @PreAuthorize("isAuthenticated()")
    public Object invite(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        Integer bps = body.get("proposedCommissionBps") == null ? null : Integer.valueOf(body.get("proposedCommissionBps").toString());
        return agencies.invite(currentUser.require(authentication), id,
                String.valueOf(body.get("email")),
                body.get("role") == null ? "GUIDE" : body.get("role").toString(),
                bps,
                body.get("note") == null ? null : body.get("note").toString());
    }

    @GetMapping("/api/v1/invites/{token}")
    public Object preview(@PathVariable String token) {
        return agencies.preview(token);
    }

    @PostMapping("/api/v1/invites/{token}/accept")
    @PreAuthorize("isAuthenticated()")
    public Object accept(Authentication authentication, @PathVariable String token, @RequestBody(required = false) Map<String, Object> body) {
        boolean confirm = body != null && Boolean.TRUE.equals(body.get("confirmLeaveCurrent"));
        var member = agencies.accept(currentUser.require(authentication), token, confirm);
        return Map.of("id", member.getId(), "role", member.getRole().name());
    }

    @PostMapping("/api/v1/invites/{token}/decline")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> decline(Authentication authentication, @PathVariable String token) {
        agencies.declineInvite(currentUser.require(authentication), token);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/agencies/{id}/members/{memberId}/remove")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> remove(Authentication authentication, @PathVariable Long id, @PathVariable Long memberId, @RequestBody Map<String, Object> body) {
        agencies.removeMember(currentUser.require(authentication), id, memberId,
                body.get("reason") == null ? "" : body.get("reason").toString(),
                Boolean.TRUE.equals(body.get("reassignLater")));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/agencies/{id}/documents")
    @PreAuthorize("isAuthenticated()")
    public Object document(Authentication authentication, @PathVariable Long id,
                           @RequestParam String type,
                           @RequestParam(required = false) String number,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresOn,
                           @RequestParam MultipartFile file) {
        return agencies.addDocument(currentUser.require(authentication), id, type, number, expiresOn, file);
    }

    @GetMapping("/api/v1/agencies/public")
    public Object publicList(@RequestParam(required = false) String q) {
        return agencies.publicAgencies(q);
    }

    @GetMapping("/api/v1/agencies/public/{slug}")
    public Object publicOne(@PathVariable String slug) {
        return agencies.publicAgency(slug);
    }

    @GetMapping("/api/v1/agencies/{id}/bookings")
    @PreAuthorize("isAuthenticated()")
    public Object agencyBookings(Authentication authentication, @PathVariable Long id) {
        access.require(currentUser.require(authentication), id, "agency.bookings");
        return guideDesk.agencyBookings(id);
    }

    @PostMapping("/api/v1/bookings/{id}/assign")
    @PreAuthorize("isAuthenticated()")
    public Object assign(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        var booking = agencies.assign(currentUser.require(authentication), id,
                Long.valueOf(body.get("guideProfileId").toString()),
                body.get("overrideReason") == null ? null : body.get("overrideReason").toString());
        return Map.of("id", booking.getId(), "assignmentStatus", booking.getAssignmentStatus().name());
    }

    @GetMapping("/api/v1/agencies/{id}/earnings")
    @PreAuthorize("isAuthenticated()")
    public Object earningsAgency(Authentication authentication, @PathVariable Long id) {
        return agencies.agencyEarnings(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/agencies/{id}/commission-rules")
    @PreAuthorize("isAuthenticated()")
    public Object rule(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        return agencies.addRule(currentUser.require(authentication), id,
                String.valueOf(body.get("scope")),
                body.get("memberId") == null ? null : Long.valueOf(body.get("memberId").toString()),
                body.get("tourId") == null ? null : Long.valueOf(body.get("tourId").toString()),
                String.valueOf(body.get("type")),
                body.get("valueBps") == null ? null : Integer.valueOf(body.get("valueBps").toString()),
                body.get("fixedAmount") == null ? null : new java.math.BigDecimal(body.get("fixedAmount").toString()),
                body.get("effectiveFrom") == null ? null : LocalDate.parse(body.get("effectiveFrom").toString()));
    }

    @GetMapping("/api/v1/agencies/{id}/conversations")
    @PreAuthorize("isAuthenticated()")
    public Object inbox(Authentication authentication, @PathVariable Long id) {
        return agencies.agencyInbox(currentUser.require(authentication), id);
    }

    @PutMapping("/api/v1/tours/{id}/assignees")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> assignees(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        java.util.List<Long> ids = new java.util.ArrayList<>();
        Object raw = body.get("eligibleGuideIds");
        if (raw instanceof java.util.List<?> list) {
            for (Object item : list) ids.add(Long.valueOf(item.toString()));
        }
        agencies.setAssignees(currentUser.require(authentication), id,
                body.get("defaultGuideId") == null ? null : Long.valueOf(body.get("defaultGuideId").toString()),
                ids);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/admin/agencies")
    @PreAuthorize("hasRole('ADMIN')")
    public Object adminAgencies(Authentication authentication,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(required = false) String region,
                                 @RequestParam(required = false) String specialty,
                                 @RequestParam(required = false) String compliance) {
        return queue.workspace(currentUser.require(authentication), status, q, region, specialty, compliance);
    }

    @GetMapping("/api/v1/admin/agencies/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Object adminAgency(Authentication authentication, @PathVariable Long id) {
        return queue.detail(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/admin/agencies/invites")
    @PreAuthorize("hasRole('ADMIN')")
    public Object inviteAgency(Authentication authentication, @RequestBody Map<String, String> body) {
        return queue.inviteOperator(currentUser.require(authentication), body.get("email"), body.get("name"),
                body.get("region"), body.get("specialty"));
    }

    @PostMapping("/api/v1/admin/agencies/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public Object approve(Authentication authentication, @PathVariable Long id,
                           @RequestBody(required = false) Map<String, Object> body) {
        boolean acknowledge = body != null && Boolean.TRUE.equals(body.get("acknowledgeGaps"));
        return queue.approve(currentUser.require(authentication), id, acknowledge);
    }

    @PostMapping("/api/v1/admin/agencies/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public Object reject(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return queue.reject(currentUser.require(authentication), id, body.get("reasonCode"), body.get("note"));
    }

    @PostMapping("/api/v1/admin/agencies/{id}/request-changes")
    @PreAuthorize("hasRole('ADMIN')")
    public Object requestChanges(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return queue.requestChanges(currentUser.require(authentication), id, body.get("note"));
    }

    @PostMapping("/api/v1/admin/agencies/{id}/suspend")
    @PreAuthorize("hasRole('ADMIN')")
    public Object suspend(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return queue.suspend(currentUser.require(authentication), id, body.get("reasonCode"), body.get("note"));
    }

    @PostMapping("/api/v1/admin/agencies/{id}/reinstate")
    @PreAuthorize("hasRole('ADMIN')")
    public Object reinstate(Authentication authentication, @PathVariable Long id) {
        return queue.reinstate(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/admin/agencies/{id}/reopen")
    @PreAuthorize("hasRole('ADMIN')")
    public Object reopen(Authentication authentication, @PathVariable Long id) {
        return queue.reopen(currentUser.require(authentication), id);
    }

    @PostMapping("/api/v1/admin/agencies/{id}/notes")
    @PreAuthorize("hasRole('ADMIN')")
    public Object addNote(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, String> body) {
        return queue.addNote(currentUser.require(authentication), id, body.get("body"));
    }

    @PostMapping("/api/v1/admin/agencies/{id}/commission")
    @PreAuthorize("hasRole('ADMIN')")
    public Object commission(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object raw = body.get("bps");
        int bps = raw instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(raw));
        return queue.setCommission(currentUser.require(authentication), id, bps);
    }

    @PostMapping("/api/v1/admin/agencies/documents/{id}/verification")
    @PreAuthorize("hasRole('ADMIN')")
    public Object verifyDocument(Authentication authentication, @PathVariable Long id, @RequestBody Map<String, Object> body) {
        return queue.setDocumentVerified(currentUser.require(authentication), id, Boolean.TRUE.equals(body.get("verified")));
    }

    @GetMapping("/api/v1/admin/documents/{type}/{id}/download")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> download(Authentication authentication, @PathVariable String type, @PathVariable Long id) {
        return Map.of("url", agencies.adminDocumentUrl(currentUser.require(authentication), type, id));
    }

    private static LocalDate date(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private static LocalTime time(String value) {
        return value == null || value.isBlank() ? null : LocalTime.parse(value);
    }
}
