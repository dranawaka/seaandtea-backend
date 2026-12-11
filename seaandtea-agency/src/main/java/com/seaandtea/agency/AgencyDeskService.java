package com.seaandtea.agency;

import com.seaandtea.entity.*;
import com.seaandtea.entity.AgencyVocabulary.*;
import com.seaandtea.entity.Booking.BookingStatus;
import com.seaandtea.exception.ConflictException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import com.seaandtea.service.FileUploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AgencyDeskService {

    private static final Set<String> RESERVED = Set.of("new", "public", "mine", "admin", "slug", "me", "null");

    private final AgencyRepository agencies;
    private final AgencyMemberRepository members;
    private final AgencyInviteRepository invites;
    private final AgencyDocumentRepository documents;
    private final ListingFeeRepository fees;
    private final AuditEventRepository audit;
    private final BookingRepository bookings;
    private final CommissionRuleRepository rules;
    private final BookingSplitRepository splits;
    private final MessageRepository messages;
    private final GuideRepository guides;
    private final TourRepository tours;
    private final TourEligibleGuideRepository eligible;
    private final UserRepository users;
    private final AgencyAccessService access;
    private final FileUploadService uploads;
    private final GuideDeskService guideDesk;

    @Transactional
    public Agency create(User user, String name, String slug, String kind) {
        ensureGuide(user);
        if (user.getRole() != User.UserRole.GUIDE && user.getRole() != User.UserRole.ADMIN) {
            throw new AccessDeniedException("Create a guide or agency account before opening an agency");
        }
        if (access.activeMembership(user).isPresent()) {
            throw new ConflictException("You already belong to an agency");
        }
        String clean = normalizeSlug(slug);
        if (agencies.existsBySlug(clean)) {
            throw new ConflictException("That address is taken");
        }
        Agency agency = agencies.save(Agency.builder()
                .name(name)
                .slug(clean)
                .kind(kind == null ? AgencyKind.TOUR_OPERATOR : AgencyKind.valueOf(kind))
                .status(AgencyStatus.DRAFT)
                .createdByUserId(user.getId())
                .build());
        AgencyMember owner = AgencyMember.builder()
                .agency(agency)
                .user(user)
                .role(AgencyRole.OWNER)
                .kind(MemberKind.MEMBER)
                .status(MemberStatus.ACTIVE)
                .showOnPublicPage(true)
                .build();
        owner.refreshActiveKey();
        members.save(owner);
        audit(user, "AGENCY_CREATED", "AGENCY", agency.getId(), agency.getId());
        return agency;
    }

    @Transactional
    public Agency update(User user, Long agencyId, Map<String, Object> body) {
        Agency agency = access.requireAgency(user, agencyId, body.containsKey("legalName") || body.containsKey("slug") ? "agency.legal" : "agency.edit");
        if (body.get("name") != null) agency.setName(body.get("name").toString());
        if (body.get("tagline") != null) agency.setTagline(trim(body.get("tagline"), 140));
        if (body.get("description") != null) agency.setDescription(body.get("description").toString());
        if (body.get("publicEmail") != null) agency.setPublicEmail(body.get("publicEmail").toString());
        if (body.get("publicPhone") != null) agency.setPublicPhone(body.get("publicPhone").toString());
        if (body.get("website") != null) agency.setWebsite(body.get("website").toString());
        if (body.get("addressLine") != null) agency.setAddressLine(body.get("addressLine").toString());
        if (body.get("city") != null) agency.setCity(body.get("city").toString());
        if (body.get("slug") != null && agency.getStatus() == AgencyStatus.DRAFT) {
            agency.setSlug(normalizeSlug(body.get("slug").toString()));
        }
        if (body.get("allowMemberPersonalTours") instanceof Boolean allowed) {
            agency.setAllowMemberPersonalTours(allowed);
        }
        if (body.get("assignmentMode") != null) {
            agency.setAssignmentMode(AssignmentMode.valueOf(body.get("assignmentMode").toString()));
        }
        return agencies.save(agency);
    }

    @Transactional
    public Agency submit(User user, Long agencyId) {
        Agency agency = access.requireAgency(user, agencyId, "agency.documents");
        boolean business = documents.findByAgencyId(agencyId).stream().anyMatch(doc -> doc.getType() == AgencyDocType.BUSINESS_REGISTRATION);
        boolean sltda = documents.findByAgencyId(agencyId).stream().anyMatch(doc -> doc.getType() == AgencyDocType.SLTDA_REGISTRATION);
        if (!business || !sltda) {
            throw new IllegalArgumentException("Business registration and SLTDA registration are required");
        }
        agency.setStatus(AgencyStatus.PENDING);
        agency.setSubmittedAt(LocalDateTime.now());
        agency.setSlaPausedAt(null);
        agency.setChangesRequestedNote(null);
        return agencies.save(agency);
    }

    @Transactional
    public Map<String, Object> invite(User user, Long agencyId, String email, String role, Integer bps, String note) {
        access.require(user, agencyId, "agency.invite");
        AgencyRole invitedRole = AgencyRole.valueOf(role == null ? "GUIDE" : role);
        if (invitedRole == AgencyRole.OWNER && user.getRole() != User.UserRole.ADMIN) {
            throw new AccessDeniedException("Transfer ownership to change who owns the agency");
        }
        long sentToday = invites.countByAgencyIdAndCreatedAtAfter(agencyId, LocalDateTime.now().minusDays(1));
        if (sentToday >= 20) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Invite limit reached for today");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (invites.findByAgencyIdAndEmailAndStatus(agencyId, normalized, InviteStatus.PENDING).isPresent()) {
            throw new ConflictException("An invite is already waiting for that email");
        }
        String raw = UUID.randomUUID().toString().replace("-", "");
        Agency agency = agencies.findById(agencyId).orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
        AgencyInvite invite = invites.save(AgencyInvite.builder()
                .agency(agency)
                .email(normalized)
                .role(invitedRole)
                .proposedCommissionBps(bps)
                .note(note == null ? null : note.substring(0, Math.min(300, note.length())))
                .tokenHash(hash(raw))
                .status(InviteStatus.PENDING)
                .invitedByUserId(user.getId())
                .expiresAt(LocalDateTime.now().plusDays(14))
                .build());
        Map<String, Object> body = inviteView(invite, false);
        body.put("token", raw);
        body.put("path", "/invite/" + raw);
        return body;
    }

    @Transactional
    public Map<String, Object> preview(String token) {
        AgencyInvite invite = pending(token);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agencyName", invite.getAgency().getName());
        body.put("role", invite.getRole().name());
        body.put("expiresAt", invite.getExpiresAt());
        body.put("commissionBps", invite.getProposedCommissionBps());
        users.findById(invite.getInvitedByUserId() == null ? -1 : invite.getInvitedByUserId())
                .ifPresent(inviter -> body.put("inviterFirstName", inviter.getFirstName()));
        return body;
    }

    @Transactional
    public AgencyMember accept(User user, String token, boolean confirmLeave) {
        AgencyInvite invite = pending(token);
        if (user.getEmail() == null || !user.getEmail().equalsIgnoreCase(invite.getEmail())) {
            throw new AccessDeniedException("Sign in with the email this invitation was sent to");
        }
        ensureGuide(user);
        access.activeMembership(user).ifPresent(current -> {
            if (!confirmLeave) {
                throw new ConflictException("Leave " + current.getAgency().getName() + " and join " + invite.getAgency().getName());
            }
            endMembership(current, user, MemberStatus.LEFT, "Joined another agency");
        });
        AgencyMember member = AgencyMember.builder()
                .agency(invite.getAgency())
                .user(user)
                .role(invite.getRole())
                .kind(MemberKind.MEMBER)
                .status(MemberStatus.ACTIVE)
                .showOnPublicPage(true)
                .build();
        member.refreshActiveKey();
        member = members.save(member);
        invite.setStatus(InviteStatus.ACCEPTED);
        invite.setAcceptedAt(LocalDateTime.now());
        invite.setAcceptedByUserId(user.getId());
        invites.save(invite);
        return member;
    }

    @Transactional
    public void declineInvite(User user, String token) {
        AgencyInvite invite = pending(token);
        if (user.getEmail() == null || !user.getEmail().equalsIgnoreCase(invite.getEmail())) {
            throw new AccessDeniedException("Sign in with the email this invitation was sent to");
        }
        invite.setStatus(InviteStatus.DECLINED);
        invites.save(invite);
    }

    @Transactional
    public void removeMember(User user, Long agencyId, Long memberId, String reason, boolean reassignLater) {
        access.require(user, agencyId, "agency.members.remove");
        AgencyMember member = members.findById(memberId).orElseThrow(() -> new ResourceNotFoundException("Member not found"));
        if (!agencyId.equals(member.getAgency().getId())) {
            throw new ResourceNotFoundException("Member not found");
        }
        if (member.getRole() == AgencyRole.OWNER) {
            throw new ConflictException("Transfer ownership before removing an owner");
        }
        if (!reassignLater && hasNearBooking(member)) {
            throw new ConflictException("This guide has a confirmed booking in the next 7 days");
        }
        endMembership(member, user, MemberStatus.REMOVED, reason);
        Guide guide = guides.findByUserId(member.getUser().getId()).orElse(null);
        if (guide != null) {
            bookings.findByAssignedGuideId(guide.getId()).stream()
                    .filter(booking -> booking.getAgency() != null && agencyId.equals(booking.getAgency().getId()))
                    .filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.PENDING)
                    .filter(booking -> booking.getBookingDate() != null && !booking.getBookingDate().isBefore(LocalDate.now()))
                    .forEach(booking -> {
                        booking.setAssignmentStatus(AssignmentStatus.NEEDS_REASSIGNMENT);
                        booking.setAssignedGuide(null);
                        bookings.save(booking);
                    });
        }
    }

    @Transactional
    public void leave(User user, Long agencyId) {
        AgencyMember member = access.activeMembership(user).orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
        if (!agencyId.equals(member.getAgency().getId())) {
            throw new ResourceNotFoundException("Agency not found");
        }
        if (member.getRole() == AgencyRole.OWNER && members.countByAgencyIdAndRoleAndStatus(agencyId, AgencyRole.OWNER, MemberStatus.ACTIVE) <= 1) {
            throw new ConflictException("Transfer ownership before you leave");
        }
        endMembership(member, user, MemberStatus.LEFT, "Left the agency");
    }

    @Transactional
    public void transfer(User user, Long agencyId, Long toMemberId) {
        access.require(user, agencyId, "agency.transfer");
        AgencyMember target = members.findById(toMemberId).orElseThrow(() -> new ResourceNotFoundException("Member not found"));
        if (!agencyId.equals(target.getAgency().getId()) || target.getStatus() != MemberStatus.ACTIVE) {
            throw new ResourceNotFoundException("Member not found");
        }
        AgencyMember owner = access.activeMembership(user).orElseThrow();
        owner.setRole(AgencyRole.MANAGER);
        members.save(owner);
        target.setRole(AgencyRole.OWNER);
        members.save(target);
        audit(user, "OWNERSHIP_TRANSFERRED", "AGENCY", agencyId, agencyId);
    }

    @Transactional
    public AgencyDocument addDocument(User user, Long agencyId, String type, String number, LocalDate expires, MultipartFile file) {
        access.require(user, agencyId, "agency.documents");
        Agency agency = agencies.findById(agencyId).orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
        String key = uploads.uploadPrivate(file, "agency/" + agencyId);
        return documents.save(AgencyDocument.builder()
                .agency(agency)
                .type(AgencyDocType.valueOf(type))
                .number(number)
                .expiresOn(expires)
                .fileUrl(key)
                .status(DocStatus.PENDING)
                .submittedBy(user.getId())
                .build());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> publicAgency(String slug) {
        Agency agency = agencies.findBySlug(slug).filter(row -> row.getStatus() == AgencyStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
        Map<String, Object> body = publicShape(agency);
        List<Map<String, Object>> team = new ArrayList<>();
        if (Boolean.TRUE.equals(agency.getShowTeamPublicly())) {
            for (AgencyMember member : members.findByAgencyIdAndStatus(agency.getId(), MemberStatus.ACTIVE)) {
                if (!Boolean.TRUE.equals(member.getShowOnPublicPage())) continue;
                guides.findByUserId(member.getUser().getId())
                        .filter(guide -> guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED)
                        .ifPresent(guide -> {
                            Map<String, Object> card = new LinkedHashMap<>();
                            card.put("id", guide.getId());
                            card.put("name", member.getUser().getFirstName() + " " + member.getUser().getLastName());
                            card.put("title", member.getTitle());
                            card.put("photoUrl", member.getUser().getProfilePictureUrl());
                            team.add(card);
                        });
            }
        }
        body.put("team", team);
        return body;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> publicAgencies(String q) {
        return agencies.findAll().stream()
                .filter(agency -> agency.getStatus() == AgencyStatus.VERIFIED)
                .filter(agency -> q == null || q.isBlank() || agency.getName().toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))
                .map(this::publicShape)
                .toList();
    }

    @Transactional
    public Agency adminSetStatus(User admin, Long agencyId, AgencyStatus status, String reason) {
        if (admin.getRole() != User.UserRole.ADMIN) {
            throw new AccessDeniedException("You cannot do that");
        }
        Agency agency = agencies.findById(agencyId).orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
        agency.setStatus(status);
        if (status == AgencyStatus.VERIFIED) {
            agency.setVerifiedAt(LocalDateTime.now());
            agency.setVerifiedBy(admin.getId());
        }
        if (status == AgencyStatus.REJECTED) agency.setRejectedReason(reason);
        if (status == AgencyStatus.SUSPENDED) agency.setSuspendedReason(reason);
        if (status == AgencyStatus.CLOSED) agency.setClosedAt(LocalDateTime.now());
        audit(admin, "AGENCY_" + status.name(), "AGENCY", agencyId, agencyId);
        return agencies.save(agency);
    }

    @Transactional
    public String adminDocumentUrl(User admin, String type, Long id) {
        if (admin.getRole() != User.UserRole.ADMIN) {
            throw new AccessDeniedException("You cannot do that");
        }
        String key = "licence".equals(type)
                ? null
                : documents.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document not found")).getFileUrl();
        audit(admin, "DOCUMENT_READ", type, id, null);
        return uploads.signedPrivateUrl(key);
    }

    @Transactional
    public CommissionRule addRule(User user, Long agencyId, String scope, Long memberId, Long tourId, String type, Integer bps, java.math.BigDecimal fixed, LocalDate from) {
        access.require(user, agencyId, "agency.commission");
        Agency agency = agencies.findById(agencyId).orElseThrow();
        rules.findByAgencyIdAndScopeAndSupersededAtIsNull(agencyId, CommissionScope.valueOf(scope)).forEach(existing -> {
            boolean sameTarget = Objects.equals(existing.getMemberId(), memberId) && Objects.equals(existing.getTourId(), tourId);
            if (sameTarget) {
                existing.setSupersededAt(LocalDateTime.now());
                rules.save(existing);
            }
        });
        return rules.save(CommissionRule.builder()
                .agency(agency)
                .scope(CommissionScope.valueOf(scope))
                .memberId(memberId)
                .tourId(tourId)
                .type(CommissionType.valueOf(type))
                .valueBps(bps)
                .fixedAmount(fixed)
                .currency("USD")
                .effectiveFrom(from == null ? LocalDate.now() : from)
                .createdByUserId(user.getId())
                .build());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> agencyEarnings(User user, Long agencyId) {
        access.require(user, agencyId, "agency.earnings");
        boolean totals = access.permissions(user, access.activeMembership(user).orElse(null)).contains("agency.earnings.totals")
                || user.getRole() == User.UserRole.ADMIN;
        List<BookingSplit> rows = splits.findByAgencyId(agencyId);
        Map<String, Object> body = new LinkedHashMap<>();
        if (totals) {
            body.put("bookedValue", rows.stream().map(BookingSplit::getGrossAmount).filter(Objects::nonNull).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
            body.put("agencyShare", rows.stream().map(BookingSplit::getAgencyAmount).filter(Objects::nonNull).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
            body.put("guideShare", rows.stream().map(BookingSplit::getGuideAmount).filter(Objects::nonNull).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
            body.put("rows", rows);
        } else {
            Guide guide = guideDesk.requireGuide(user);
            body.put("rows", rows.stream().filter(row -> guide.getId().equals(row.getGuideProfileId())).toList());
        }
        return body;
    }

    @Transactional
    public Booking assign(User user, Long bookingId, Long guideProfileId, String overrideReason) {
        Booking booking = bookings.findById(bookingId).orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getAgency() == null) {
            throw new ConflictException("This booking is not an agency booking");
        }
        access.require(user, booking.getAgency().getId(), "agency.assign");
        Guide guide = guides.findById(guideProfileId).orElseThrow(() -> new ResourceNotFoundException("Guide not found"));
        List<String> conflicts = new ArrayList<>();
        var membership = members.findByUserIdAndStatus(guide.getUser().getId(), MemberStatus.ACTIVE);
        if (membership.isEmpty() || !booking.getAgency().getId().equals(membership.get().getAgency().getId())) {
            conflicts.add("Not a member of this agency");
        }
        if (guide.getVerificationStatus() != Guide.VerificationStatus.VERIFIED) {
            conflicts.add("Guide is not verified");
        }
        boolean busy = bookings.findByAssignedGuideId(guide.getId()).stream().anyMatch(other ->
                other.getStatus() == BookingStatus.CONFIRMED
                        && other.getBookingDate() != null
                        && other.getBookingDate().equals(booking.getBookingDate())
                        && !other.getId().equals(booking.getId()));
        if (busy) conflicts.add("Guide already has a confirmed booking that day");
        if (!conflicts.isEmpty() && (overrideReason == null || overrideReason.isBlank())) {
            throw new ConflictException("This guide is not available", conflicts);
        }
        booking.setAssignedGuide(guide);
        booking.setAssignmentStatus(AssignmentStatus.OFFERED);
        booking.setAssignedAt(LocalDateTime.now());
        booking.setAssignedByUserId(user.getId());
        return bookings.save(booking);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> agencyInbox(User user, Long agencyId) {
        access.require(user, agencyId, "agency.inbox");
        return messages.findByAgencyIdOrderByCreatedAtDesc(agencyId).stream().map(message -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", message.getId());
            row.put("message", message.getMessage());
            row.put("createdAt", message.getCreatedAt());
            row.put("senderId", message.getSender() == null ? null : message.getSender().getId());
            row.put("senderFirstName", message.getSender() == null ? null : message.getSender().getFirstName());
            row.put("receiverId", message.getReceiver() == null ? null : message.getReceiver().getId());
            return row;
        }).toList();
    }

    @Transactional
    public void setAssignees(User user, Long tourId, Long defaultGuideId, List<Long> eligibleIds) {
        Tour tour = tours.findById(tourId).orElseThrow(() -> new ResourceNotFoundException("Tour not found"));
        if (tour.getAgency() == null) {
            throw new ConflictException("This tour is not run by an agency");
        }
        access.require(user, tour.getAgency().getId(), "agency.tours");
        eligible.deleteByTourId(tourId);
        if (eligibleIds != null) {
            for (Long id : eligibleIds) {
                eligible.save(TourEligibleGuide.builder().tourId(tourId).guideProfileId(id).defaultGuide(id.equals(defaultGuideId)).build());
            }
        }
        if (defaultGuideId != null) {
            guides.findById(defaultGuideId).ifPresent(tour::setGuide);
            tours.save(tour);
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<Map<String, Object>> listMembers(User user, Long agencyId) {
        access.require(user, agencyId, "agency.view");
        boolean seesCommission = access.permissions(user, access.activeMembership(user).orElse(null)).contains("agency.members.role");
        return members.findByAgencyIdAndStatus(agencyId, MemberStatus.ACTIVE).stream().map(member -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", member.getId());
            row.put("role", member.getRole().name());
            row.put("title", member.getTitle());
            row.put("showOnPublicPage", member.getShowOnPublicPage());
            if (member.getUser() != null) {
                row.put("firstName", member.getUser().getFirstName());
                row.put("lastName", member.getUser().getLastName());
            }
            if (seesCommission) {
                row.put("commissionVisible", true);
            }
            return row;
        }).toList();
    }

    public List<Agency> adminList(User admin, String status) {
        if (admin.getRole() != User.UserRole.ADMIN) throw new AccessDeniedException("You cannot do that");
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return agencies.findAll();
        return agencies.findByStatus(AgencyStatus.valueOf(status), PageRequest.of(0, 100)).getContent();
    }

    private void endMembership(AgencyMember member, User actor, MemberStatus status, String reason) {
        member.setStatus(status);
        member.setEndedAt(LocalDateTime.now());
        member.setEndedReason(reason);
        member.setEndedByUserId(actor.getId());
        member.refreshActiveKey();
        members.save(member);
    }

    private boolean hasNearBooking(AgencyMember member) {
        Guide guide = guides.findByUserId(member.getUser().getId()).orElse(null);
        if (guide == null) return false;
        LocalDate limit = LocalDate.now().plusDays(7);
        return bookings.findByAssignedGuideId(guide.getId()).stream().anyMatch(booking ->
                booking.getStatus() == BookingStatus.CONFIRMED
                        && booking.getBookingDate() != null
                        && !booking.getBookingDate().isBefore(LocalDate.now())
                        && !booking.getBookingDate().isAfter(limit));
    }

    private AgencyInvite pending(String token) {
        AgencyInvite invite = invites.findByTokenHash(hash(token)).orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        if (invite.getStatus() != InviteStatus.PENDING || invite.getExpiresAt().isBefore(LocalDateTime.now())) {
            invite.setStatus(InviteStatus.EXPIRED);
            invites.save(invite);
            throw new ResourceNotFoundException("This invitation has expired");
        }
        return invite;
    }

    private Map<String, Object> publicShape(Agency agency) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", agency.getId());
        body.put("slug", agency.getSlug());
        body.put("name", agency.getName());
        body.put("tagline", agency.getTagline());
        body.put("description", agency.getDescription());
        body.put("logoUrl", agency.getLogoUrl());
        body.put("coverUrl", agency.getCoverUrl());
        body.put("website", agency.getWebsite());
        body.put("city", agency.getCity());
        body.put("languages", agency.getLanguages());
        body.put("regions", agency.getRegions());
        body.put("verifiedAt", agency.getVerifiedAt());
        return body;
    }

    private Map<String, Object> inviteView(AgencyInvite invite, boolean includeEmail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", invite.getId());
        body.put("role", invite.getRole().name());
        body.put("status", invite.getStatus().name());
        body.put("expiresAt", invite.getExpiresAt());
        if (includeEmail) body.put("email", invite.getEmail());
        return body;
    }

    private void audit(User actor, String action, String type, Long subjectId, Long agencyId) {
        audit.save(AuditEvent.builder()
                .actorUserId(actor == null ? null : actor.getId())
                .actorRole(actor == null || actor.getRole() == null ? null : actor.getRole().name())
                .action(action)
                .subjectType(type)
                .subjectId(subjectId)
                .agencyId(agencyId)
                .build());
    }

    private void ensureGuide(User user) {
        if (user.getRole() != User.UserRole.USER) {
            return;
        }
        user.setRole(User.UserRole.GUIDE);
        users.save(user);
        if (guides.findByUserId(user.getId()).isEmpty()) {
            guides.save(Guide.builder()
                    .user(user)
                    .bio("")
                    .isAvailable(true)
                    .verificationStatus(Guide.VerificationStatus.PENDING)
                    .build());
        }
    }

    private static String normalizeSlug(String slug) {
        if (slug == null) throw new IllegalArgumentException("Choose an address");
        String clean = slug.trim().toLowerCase(Locale.ROOT);
        if (!clean.matches("[a-z0-9-]{3,60}") || RESERVED.contains(clean)) {
            throw new IllegalArgumentException("Choose a different address");
        }
        return clean;
    }

    private static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not store the invitation");
        }
    }

    private static String trim(Object value, int max) {
        String text = value.toString();
        return text.length() <= max ? text : text.substring(0, max);
    }
}
