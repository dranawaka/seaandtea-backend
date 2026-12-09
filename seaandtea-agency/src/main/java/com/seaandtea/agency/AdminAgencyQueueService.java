package com.seaandtea.agency;

import com.seaandtea.entity.*;
import com.seaandtea.entity.AgencyVocabulary.*;
import com.seaandtea.entity.EnquiryVocabulary.OutboxStatus;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Admin review queue for tour operators.
 * The account model has a single ADMIN role; that role is the operations role
 * allowed to approve, reject, suspend, and edit commission.
 */
@Service
@RequiredArgsConstructor
public class AdminAgencyQueueService {

    public static final List<String> REGIONS = List.of(
            "South Coast", "Hill Country", "Cultural Triangle", "West Coast", "East Coast", "North");
    public static final List<String> SPECIALTIES = List.of(
            "Tea Estates & Trekking", "Surfing & Marine", "Cultural & Wildlife", "Culinary & Heritage", "Transfers");
    public static final Map<String, String> REASON_CODES;

    private static final List<AgencyDocType> REQUIRED = List.of(
            AgencyDocType.BUSINESS_REGISTRATION, AgencyDocType.SLTDA_REGISTRATION, AgencyDocType.INSURANCE);
    private static final Map<AgencyDocType, String> DOC_LABELS = Map.of(
            AgencyDocType.BUSINESS_REGISTRATION, "Business Registration",
            AgencyDocType.SLTDA_REGISTRATION, "SLTDA Travel Agent License",
            AgencyDocType.INSURANCE, "Public Liability Insurance");
    private static final ZoneId COLOMBO = ZoneId.of("Asia/Colombo");
    private static final int SLA_TARGET_HOURS = 24;
    private static final int OVERDUE_HOURS = 48;
    private static final Set<String> RESERVED = Set.of("new", "public", "mine", "admin", "slug", "me", "null", "invite", "invites");

    static {
        Map<String, String> reasons = new LinkedHashMap<>();
        reasons.put("EXPIRED_SLTDA", "Expired SLTDA License");
        reasons.put("UNVERIFIABLE_REGISTRATION", "Unverifiable Business Registration");
        reasons.put("SAFETY_POLICY", "Safety/Policy Violation");
        reasons.put("DUPLICATE_ACCOUNT", "Duplicate Account");
        reasons.put("OTHER", "Other");
        REASON_CODES = Collections.unmodifiableMap(reasons);
    }

    private final AgencyRepository agencies;
    private final AgencyMemberRepository members;
    private final AgencyDocumentRepository documents;
    private final AgencyAdminNoteRepository notes;
    private final AuditEventRepository auditEvents;
    private final TourRepository tours;
    private final ReviewRepository reviews;
    private final UserRepository users;
    private final NotificationOutboxRepository outbox;
    private final AgencyDeskService desk;

    @Transactional(readOnly = true)
    public Map<String, Object> workspace(User admin, String status, String q, String region, String specialty, String compliance) {
        requireAdmin(admin);
        String statusFilter = normalizeStatus(status);
        String complianceFilter = normalizeCompliance(compliance);
        List<Agency> all = agencies.findAll();
        Indexes indexes = index(all);
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now(COLOMBO);

        List<Agency> visible = all.stream()
                .filter(agency -> statusFilter == null || agency.getStatus().name().equals(statusFilter))
                .filter(agency -> matchesQuery(agency, indexes, q))
                .filter(agency -> matchesRegion(agency, region))
                .filter(agency -> matchesSpecialty(agency, specialty))
                .filter(agency -> matchesCompliance(agency, indexes, complianceFilter, today))
                .sorted(queueOrder(statusFilter, now))
                .toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("summary", summary(all, indexes, now, today));
        body.put("counts", counts(all));
        body.put("regions", REGIONS);
        body.put("specialties", SPECIALTIES);
        body.put("reasons", reasonOptions());
        body.put("agencies", visible.stream().map(agency -> row(agency, indexes, now, today)).toList());
        return body;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(User admin, Long id) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> approve(User admin, Long id, boolean acknowledgeGaps) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.PENDING, "Only a pending application can be approved");
        List<String> gaps = complianceGaps(documents.findByAgencyId(id), LocalDate.now(COLOMBO));
        if (!gaps.isEmpty() && !acknowledgeGaps) {
            throw new CodedException(409, "VERIFICATION_GATE", String.join(" ", gaps), gaps);
        }
        agency.setStatus(AgencyStatus.VERIFIED);
        agency.setVerifiedAt(LocalDateTime.now());
        agency.setVerifiedBy(admin.getId());
        agency.setSlaPausedAt(null);
        stampDecision(agency);
        agencies.save(agency);
        String feed = gaps.isEmpty()
                ? "Approved and verified."
                : "Approved with outstanding compliance gaps. " + String.join(" ", gaps);
        note(admin, agency, feed);
        audit(admin, "AGENCY_VERIFIED", agency, feed);
        notifyOwner(agency, "AGENCY_WELCOME", "AGENCY_WELCOME:" + id + ":" + agency.getVerifiedAt(),
                Map.of("agency", agency.getName()));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> requestChanges(User admin, Long id, String message) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.PENDING, "Changes can only be requested on a pending application");
        String noteText = requiredText(message, "Describe what the applicant needs to fix");
        agency.setSlaPausedAt(LocalDateTime.now());
        agency.setChangesRequestedNote(clip(noteText, 1000));
        stampDecision(agency);
        agencies.save(agency);
        note(admin, agency, "Changes requested: " + noteText);
        audit(admin, "AGENCY_CHANGES_REQUESTED", agency, noteText);
        notifyOwner(agency, "AGENCY_CHANGES", "AGENCY_CHANGES:" + id + ":" + agency.getSlaPausedAt(),
                Map.of("agency", agency.getName(), "note", clip(noteText, 500)));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> reject(User admin, Long id, String reasonCode, String message) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.PENDING, "Only a pending application can be rejected");
        String reason = reasonLabel(reasonCode, message);
        agency.setStatus(AgencyStatus.REJECTED);
        agency.setRejectionCode(reasonCode);
        agency.setRejectedReason(clip(reason, 1000));
        agency.setSlaPausedAt(null);
        stampDecision(agency);
        agencies.save(agency);
        note(admin, agency, "Rejected (" + REASON_CODES.get(reasonCode) + "). " + reason);
        audit(admin, "AGENCY_REJECTED", agency, reason);
        notifyOwner(agency, "AGENCY_REJECTED", "AGENCY_REJECTED:" + id + ":" + LocalDateTime.now(),
                Map.of("agency", agency.getName(), "reason", clip(reason, 500)));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> suspend(User admin, Long id, String reasonCode, String message) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.VERIFIED, "Only a verified partner can be suspended");
        String reason = reasonLabel(reasonCode, message);
        agency.setStatus(AgencyStatus.SUSPENDED);
        agency.setSuspensionCode(reasonCode);
        agency.setSuspendedReason(clip(reason, 1000));
        agencies.save(agency);
        note(admin, agency, "Suspended (" + REASON_CODES.get(reasonCode) + "). " + reason);
        audit(admin, "AGENCY_SUSPENDED", agency, reason);
        notifyOwner(agency, "AGENCY_SUSPENDED", "AGENCY_SUSPENDED:" + id + ":" + LocalDateTime.now(),
                Map.of("agency", agency.getName(), "reason", clip(reason, 500)));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> reinstate(User admin, Long id) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.SUSPENDED, "Only a suspended partner can be reinstated");
        agency.setStatus(AgencyStatus.VERIFIED);
        agency.setSuspensionCode(null);
        agency.setSuspendedReason(null);
        agencies.save(agency);
        note(admin, agency, "Reinstated. Public experiences are visible again.");
        audit(admin, "AGENCY_REINSTATED", agency, null);
        notifyOwner(agency, "AGENCY_REINSTATED", "AGENCY_REINSTATED:" + id + ":" + LocalDateTime.now(),
                Map.of("agency", agency.getName()));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> reopen(User admin, Long id) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        requireStatus(agency, AgencyStatus.REJECTED, "Only a rejected application can be re-opened");
        agency.setStatus(AgencyStatus.PENDING);
        agency.setRejectionCode(null);
        agency.setRejectedReason(null);
        agency.setSubmittedAt(LocalDateTime.now());
        agency.setSlaPausedAt(null);
        agencies.save(agency);
        note(admin, agency, "Re-opened for review.");
        audit(admin, "AGENCY_REOPENED", agency, null);
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> addNote(User admin, Long id, String body) {
        requireAdmin(admin);
        Agency agency = requireAgency(id);
        String text = requiredText(body, "Write a note before saving");
        note(admin, agency, text);
        audit(admin, "AGENCY_NOTE", agency, clip(text, 500));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> setCommission(User admin, Long id, int bps) {
        requireAdmin(admin);
        if (bps < 0 || bps > 10_000) {
            throw new CodedException(422, "INVALID_COMMISSION", "Commission must be between 0% and 100%");
        }
        Agency agency = requireAgency(id);
        agency.setPlatformCommissionBps(bps);
        agencies.save(agency);
        audit(admin, "AGENCY_COMMISSION", agency, String.valueOf(bps));
        return detailOf(agency);
    }

    @Transactional
    public Map<String, Object> inviteOperator(User admin, String email, String name, String region, String specialty) {
        requireAdmin(admin);
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (cleanEmail.length() < 5 || !cleanEmail.contains("@") || cleanEmail.length() > 255) {
            throw new CodedException(422, "INVALID_EMAIL", "Enter the operator's email address");
        }
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.length() < 2 || cleanName.length() > 120) {
            throw new CodedException(422, "INVALID_NAME", "Enter the agency name");
        }
        String cleanRegion = canonical(region, REGIONS, "Choose a region");
        String cleanSpecialty = canonical(specialty, SPECIALTIES, "Choose a specialty");
        Agency agency = agencies.save(Agency.builder()
                .name(cleanName)
                .slug(uniqueSlug(cleanName))
                .kind(AgencyKind.TOUR_OPERATOR)
                .status(AgencyStatus.DRAFT)
                .publicEmail(cleanEmail)
                .specialty(cleanSpecialty)
                .createdByUserId(admin.getId())
                .build());
        if (cleanRegion != null) {
            agency.getRegions().add(cleanRegion);
            agencies.save(agency);
        }
        Map<String, Object> invite = desk.invite(admin, agency.getId(), cleanEmail, "OWNER", null, "Admin onboarding invite");
        String path = String.valueOf(invite.get("path"));
        notifyEmail(null, cleanEmail, "AGENCY_INVITE", "AGENCY_INVITE:" + agency.getId() + ":" + cleanEmail,
                Map.of("agency", cleanName, "path", path, "email", cleanEmail));
        audit(admin, "AGENCY_INVITED", agency, cleanEmail);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("agencyId", agency.getId());
        body.put("email", cleanEmail);
        body.put("path", path);
        return body;
    }

    @Transactional
    public Map<String, Object> setDocumentVerified(User admin, Long documentId, boolean verified) {
        requireAdmin(admin);
        AgencyDocument document = documents.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        document.setStatus(verified ? DocStatus.VERIFIED : DocStatus.PENDING);
        document.setReviewedBy(admin.getId());
        document.setReviewedAt(LocalDateTime.now());
        if (!verified) {
            document.setRejectReason(null);
        }
        documents.save(document);
        Agency agency = document.getAgency();
        refreshOverdueFlag(agency);
        agencies.save(agency);
        audit(admin, verified ? "DOCUMENT_VERIFIED" : "DOCUMENT_UNVERIFIED", agency, document.getType().name());
        return detailOf(agency);
    }

    private Map<String, Object> detailOf(Agency agency) {
        Indexes indexes = index(List.of(agency));
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now(COLOMBO);
        Map<String, Object> body = row(agency, indexes, now, today);
        body.put("description", agency.getDescription());
        body.put("legalName", agency.getLegalName());
        body.put("whatsapp", agency.getPublicWhatsapp());
        body.put("platformCommissionBps", agency.getPlatformCommissionBps());
        body.put("changesRequestedNote", agency.getChangesRequestedNote());
        body.put("rejectionCode", agency.getRejectionCode());
        body.put("rejectedReason", agency.getRejectedReason());
        body.put("suspensionCode", agency.getSuspensionCode());
        body.put("suspendedReason", agency.getSuspendedReason());
        body.put("slaPaused", agency.getSlaPausedAt() != null);
        body.put("documents", documentSlots(indexes.docs.getOrDefault(agency.getId(), List.of()), today));
        body.put("notes", noteFeed(agency.getId()));
        body.put("reasons", reasonOptions());
        return body;
    }

    private Map<String, Object> summary(List<Agency> all, Indexes indexes, LocalDateTime now, LocalDate today) {
        long pending = all.stream().filter(agency -> agency.getStatus() == AgencyStatus.PENDING).count();
        long overdue = all.stream().filter(agency -> isOverdue(agency, now)).count();
        long verified = all.stream().filter(agency -> agency.getStatus() == AgencyStatus.VERIFIED).count();
        LocalDateTime weekStart = today.with(DayOfWeek.MONDAY).atStartOfDay();
        long approvedThisWeek = all.stream()
                .filter(agency -> agency.getVerifiedAt() != null && !agency.getVerifiedAt().isBefore(weekStart))
                .count();
        List<Double> samples = new ArrayList<>();
        LocalDateTime window = now.minusDays(30);
        for (Agency agency : all) {
            if (agency.getFirstDecisionAt() == null || agency.getFirstDecisionAt().isBefore(window)) continue;
            LocalDateTime start = agency.getSubmittedAt() != null ? agency.getSubmittedAt() : agency.getCreatedAt();
            if (start == null || agency.getFirstDecisionAt().isBefore(start)) continue;
            samples.add(Duration.between(start, agency.getFirstDecisionAt()).toMinutes() / 60.0);
        }
        Double average = samples.isEmpty() ? null : Math.round(samples.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 10.0) / 10.0;
        long expiring = all.stream()
                .filter(agency -> agency.getStatus() == AgencyStatus.VERIFIED)
                .filter(agency -> credentialInWindow(indexes.docs.getOrDefault(agency.getId(), List.of()), today))
                .count();

        Map<String, Object> pendingCard = new LinkedHashMap<>();
        pendingCard.put("total", pending);
        pendingCard.put("overdue", overdue);
        Map<String, Object> verifiedCard = new LinkedHashMap<>();
        verifiedCard.put("total", verified);
        verifiedCard.put("approvedThisWeek", approvedThisWeek);
        Map<String, Object> sla = new LinkedHashMap<>();
        sla.put("hours", average);
        sla.put("targetHours", SLA_TARGET_HOURS);
        Map<String, Object> licenses = new LinkedHashMap<>();
        licenses.put("total", expiring);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("pending", pendingCard);
        summary.put("verified", verifiedCard);
        summary.put("sla", sla);
        summary.put("expiringLicenses", licenses);
        return summary;
    }

    private Map<String, Long> counts(List<Agency> all) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String status : List.of("PENDING", "VERIFIED", "REJECTED", "SUSPENDED")) {
            counts.put(status, all.stream().filter(agency -> agency.getStatus().name().equals(status)).count());
        }
        counts.put("ALL", (long) all.size());
        return counts;
    }

    private Map<String, Object> row(Agency agency, Indexes indexes, LocalDateTime now, LocalDate today) {
        List<AgencyDocument> docs = indexes.docs.getOrDefault(agency.getId(), List.of());
        List<AgencyMember> roster = indexes.members.getOrDefault(agency.getId(), List.of());
        List<Tour> experiences = indexes.tours.getOrDefault(agency.getId(), List.of());
        AgencyMember owner = roster.stream().filter(member -> member.getRole() == AgencyRole.OWNER).findFirst().orElse(null);
        User contact = owner == null ? null : owner.getUser();
        AgencyDocument sltda = best(docs, AgencyDocType.SLTDA_REGISTRATION);
        int verifiedDocs = (int) REQUIRED.stream().filter(type -> {
            AgencyDocument doc = best(docs, type);
            return doc != null && doc.getStatus() == DocStatus.VERIFIED;
        }).count();
        int guideCount = (int) roster.stream().filter(member -> member.getRole() == AgencyRole.GUIDE).count();
        if (Boolean.TRUE.equals(agency.getOwnerIsLicensedGuide())) guideCount += 1;

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", agency.getId());
        row.put("name", agency.getName());
        row.put("slug", agency.getSlug());
        row.put("status", agency.getStatus().name());
        row.put("region", agency.getRegions() == null || agency.getRegions().isEmpty() ? null : agency.getRegions().get(0));
        row.put("regions", agency.getRegions() == null ? List.of() : agency.getRegions());
        row.put("specialty", agency.getSpecialty());
        row.put("sltdaNumber", sltda == null ? null : sltda.getNumber());
        row.put("contactName", contactName(contact));
        row.put("contactEmail", contact != null && contact.getEmail() != null ? contact.getEmail() : agency.getPublicEmail());
        row.put("contactPhone", contact != null && contact.getPhone() != null ? contact.getPhone() : agency.getPublicPhone());
        row.put("complianceVerified", verifiedDocs);
        row.put("complianceTotal", REQUIRED.size());
        row.put("guideCount", guideCount);
        row.put("tourCount", experiences.size());
        row.put("rating", agency.getStatus() == AgencyStatus.VERIFIED ? rating(experiences, indexes.ratingByTour) : null);
        row.put("submittedAt", agency.getSubmittedAt() != null ? agency.getSubmittedAt() : agency.getCreatedAt());
        row.put("verifiedAt", agency.getVerifiedAt());
        row.put("updatedAt", agency.getUpdatedAt());
        row.put("overdue", isOverdue(agency, now));
        row.put("slaPaused", agency.getSlaPausedAt() != null);
        row.put("complianceOverdue", Boolean.TRUE.equals(agency.getComplianceOverdue()) || credentialExpired(docs, today));
        timeline(agency, row);
        return row;
    }

    private void timeline(Agency agency, Map<String, Object> row) {
        switch (agency.getStatus()) {
            case VERIFIED -> {
                row.put("timelineLabel", "Verified");
                row.put("timelineAt", agency.getVerifiedAt() != null ? agency.getVerifiedAt() : agency.getUpdatedAt());
            }
            case REJECTED -> {
                row.put("timelineLabel", "Rejected");
                row.put("timelineAt", agency.getFirstDecisionAt() != null ? agency.getFirstDecisionAt() : agency.getUpdatedAt());
            }
            case SUSPENDED -> {
                row.put("timelineLabel", "Suspended");
                row.put("timelineAt", agency.getUpdatedAt());
            }
            case PENDING -> {
                row.put("timelineLabel", "Submitted");
                row.put("timelineAt", agency.getSubmittedAt() != null ? agency.getSubmittedAt() : agency.getCreatedAt());
            }
            default -> {
                row.put("timelineLabel", agency.getStatus().name().charAt(0) + agency.getStatus().name().substring(1).toLowerCase(Locale.ROOT));
                row.put("timelineAt", agency.getCreatedAt());
            }
        }
    }

    private List<Map<String, Object>> documentSlots(List<AgencyDocument> docs, LocalDate today) {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (AgencyDocType type : REQUIRED) {
            AgencyDocument doc = best(docs, type);
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("id", doc == null ? null : doc.getId());
            slot.put("type", type.name());
            slot.put("label", DOC_LABELS.get(type));
            slot.put("number", doc == null ? null : doc.getNumber());
            slot.put("expiresOn", doc == null ? null : doc.getExpiresOn());
            slot.put("status", doc == null ? "MISSING" : doc.getStatus().name());
            slot.put("verified", doc != null && doc.getStatus() == DocStatus.VERIFIED);
            slot.put("hasFile", doc != null && doc.getFileUrl() != null && !doc.getFileUrl().isBlank());
            slot.put("expired", doc != null && doc.getExpiresOn() != null && doc.getExpiresOn().isBefore(today));
            slots.add(slot);
        }
        return slots;
    }

    private List<Map<String, Object>> noteFeed(Long agencyId) {
        List<AgencyAdminNote> feed = notes.findByAgencyIdOrderByCreatedAtAsc(agencyId);
        Map<Long, String> names = new HashMap<>();
        for (AgencyAdminNote item : feed) {
            if (item.getAuthorUserId() != null && !names.containsKey(item.getAuthorUserId())) {
                users.findById(item.getAuthorUserId()).ifPresent(user ->
                        names.put(user.getId(), (user.getFirstName() + " " + user.getLastName()).trim()));
            }
        }
        return feed.stream().map(item -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", item.getId());
            row.put("body", item.getBody());
            row.put("createdAt", item.getCreatedAt());
            row.put("authorName", names.get(item.getAuthorUserId()));
            return row;
        }).toList();
    }

    private Indexes index(List<Agency> all) {
        List<Long> ids = all.stream().map(Agency::getId).filter(Objects::nonNull).toList();
        Indexes indexes = new Indexes();
        if (ids.isEmpty()) return indexes;
        for (AgencyDocument doc : documents.findByAgencyIdIn(ids)) {
            Long agencyId = doc.getAgency().getId();
            indexes.docs.computeIfAbsent(agencyId, key -> new ArrayList<>()).add(doc);
        }
        for (AgencyMember member : members.findByAgencyIdInAndStatus(ids, MemberStatus.ACTIVE)) {
            indexes.members.computeIfAbsent(member.getAgency().getId(), key -> new ArrayList<>()).add(member);
        }
        List<Tour> linked = tours.findByAgency_IdIn(ids);
        List<Long> tourIds = new ArrayList<>();
        for (Tour tour : linked) {
            if (tour.getAgency() == null) continue;
            indexes.tours.computeIfAbsent(tour.getAgency().getId(), key -> new ArrayList<>()).add(tour);
            tourIds.add(tour.getId());
        }
        if (!tourIds.isEmpty()) {
            for (Object[] stats : reviews.summarizeByTourIds(tourIds)) {
                indexes.ratingByTour.put(((Number) stats[0]).longValue(),
                        new double[]{((Number) stats[1]).doubleValue(), ((Number) stats[2]).doubleValue()});
            }
        }
        return indexes;
    }

    private boolean matchesQuery(Agency agency, Indexes indexes, String q) {
        if (q == null || q.isBlank()) return true;
        String needle = q.trim().toLowerCase(Locale.ROOT);
        if (contains(agency.getName(), needle) || contains(agency.getLegalName(), needle)
                || contains(agency.getPublicEmail(), needle) || contains(agency.getPublicPhone(), needle)) {
            return true;
        }
        AgencyDocument sltda = best(indexes.docs.getOrDefault(agency.getId(), List.of()), AgencyDocType.SLTDA_REGISTRATION);
        if (sltda != null && contains(sltda.getNumber(), needle)) return true;
        for (AgencyMember member : indexes.members.getOrDefault(agency.getId(), List.of())) {
            User user = member.getUser();
            if (user == null) continue;
            String person = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                    + (user.getLastName() == null ? "" : user.getLastName())).toLowerCase(Locale.ROOT);
            if (person.contains(needle) || contains(user.getEmail(), needle) || contains(user.getPhone(), needle)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesRegion(Agency agency, String region) {
        if (region == null || region.isBlank() || "ALL".equalsIgnoreCase(region)) return true;
        if (agency.getRegions() == null) return false;
        return agency.getRegions().stream().anyMatch(value -> value != null && value.equalsIgnoreCase(region.trim()));
    }

    private boolean matchesSpecialty(Agency agency, String specialty) {
        if (specialty == null || specialty.isBlank() || "ALL".equalsIgnoreCase(specialty)) return true;
        return agency.getSpecialty() != null && agency.getSpecialty().equalsIgnoreCase(specialty.trim());
    }

    private boolean matchesCompliance(Agency agency, Indexes indexes, String compliance, LocalDate today) {
        if (compliance == null) return true;
        List<AgencyDocument> docs = indexes.docs.getOrDefault(agency.getId(), List.of());
        int verified = (int) REQUIRED.stream().filter(type -> {
            AgencyDocument doc = best(docs, type);
            return doc != null && doc.getStatus() == DocStatus.VERIFIED;
        }).count();
        return switch (compliance) {
            case "ALL_VERIFIED" -> verified == REQUIRED.size();
            case "MISSING" -> verified < REQUIRED.size();
            case "EXPIRING" -> credentialInWindow(docs, today) || credentialExpired(docs, today);
            default -> true;
        };
    }

    private Comparator<Agency> queueOrder(String status, LocalDateTime now) {
        if ("PENDING".equals(status)) {
            return Comparator
                    .comparing((Agency agency) -> !isOverdue(agency, now))
                    .thenComparing(agency -> agency.getSubmittedAt() != null ? agency.getSubmittedAt() : agency.getCreatedAt(),
                            Comparator.nullsLast(Comparator.naturalOrder()));
        }
        return Comparator.comparing(
                (Agency agency) -> agency.getUpdatedAt() != null ? agency.getUpdatedAt() : agency.getCreatedAt(),
                Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private boolean isOverdue(Agency agency, LocalDateTime now) {
        if (agency.getStatus() != AgencyStatus.PENDING || agency.getSlaPausedAt() != null) return false;
        LocalDateTime start = agency.getSubmittedAt() != null ? agency.getSubmittedAt() : agency.getCreatedAt();
        return start != null && start.isBefore(now.minusHours(OVERDUE_HOURS));
    }

    private boolean credentialInWindow(List<AgencyDocument> docs, LocalDate today) {
        LocalDate horizon = today.plusDays(30);
        for (AgencyDocType type : List.of(AgencyDocType.SLTDA_REGISTRATION, AgencyDocType.INSURANCE)) {
            AgencyDocument doc = best(docs, type);
            if (doc == null || doc.getExpiresOn() == null) continue;
            if (!doc.getExpiresOn().isBefore(today) && !doc.getExpiresOn().isAfter(horizon)) return true;
        }
        return false;
    }

    private boolean credentialExpired(List<AgencyDocument> docs, LocalDate today) {
        for (AgencyDocType type : List.of(AgencyDocType.SLTDA_REGISTRATION, AgencyDocType.INSURANCE)) {
            AgencyDocument doc = best(docs, type);
            if (doc != null && doc.getExpiresOn() != null && doc.getExpiresOn().isBefore(today)) return true;
        }
        return false;
    }

    private List<String> complianceGaps(List<AgencyDocument> docs, LocalDate today) {
        List<String> gaps = new ArrayList<>();
        int verified = 0;
        for (AgencyDocType type : REQUIRED) {
            AgencyDocument doc = best(docs, type);
            if (doc != null && doc.getStatus() == DocStatus.VERIFIED) verified++;
            if (doc != null && doc.getExpiresOn() != null && doc.getExpiresOn().isBefore(today)) {
                gaps.add(DOC_LABELS.get(type) + " expired on " + doc.getExpiresOn() + ".");
            }
        }
        if (verified < REQUIRED.size()) {
            gaps.add(0, "Only " + verified + " of " + REQUIRED.size() + " compliance documents are marked verified.");
        }
        return gaps;
    }

    private void refreshOverdueFlag(Agency agency) {
        List<AgencyDocument> docs = documents.findByAgencyId(agency.getId());
        agency.setComplianceOverdue(credentialExpired(docs, LocalDate.now(COLOMBO)));
    }

    private AgencyDocument best(List<AgencyDocument> docs, AgencyDocType type) {
        AgencyDocument chosen = null;
        for (AgencyDocument doc : docs) {
            if (doc.getType() != type) continue;
            if (chosen == null) {
                chosen = doc;
                continue;
            }
            boolean docVerified = doc.getStatus() == DocStatus.VERIFIED;
            boolean chosenVerified = chosen.getStatus() == DocStatus.VERIFIED;
            if (docVerified != chosenVerified) {
                if (docVerified) chosen = doc;
                continue;
            }
            if (doc.getId() != null && (chosen.getId() == null || doc.getId() > chosen.getId())) chosen = doc;
        }
        return chosen;
    }

    private Double rating(List<Tour> experiences, Map<Long, double[]> ratingByTour) {
        double weighted = 0;
        double count = 0;
        for (Tour tour : experiences) {
            double[] stats = ratingByTour.get(tour.getId());
            if (stats == null || stats[1] == 0) continue;
            weighted += stats[0] * stats[1];
            count += stats[1];
        }
        if (count == 0) return null;
        return Math.round(weighted / count * 10.0) / 10.0;
    }

    private String reasonLabel(String reasonCode, String message) {
        if (reasonCode == null || !REASON_CODES.containsKey(reasonCode)) {
            throw new CodedException(422, "REASON_REQUIRED", "Select a reason");
        }
        String extra = message == null ? "" : message.trim();
        if ("OTHER".equals(reasonCode) && extra.isBlank()) {
            throw new CodedException(422, "REASON_REQUIRED", "Add a note for this reason");
        }
        if (extra.isBlank()) return REASON_CODES.get(reasonCode);
        return REASON_CODES.get(reasonCode) + " — " + extra;
    }

    private List<Map<String, String>> reasonOptions() {
        return REASON_CODES.entrySet().stream().map(entry -> {
            Map<String, String> option = new LinkedHashMap<>();
            option.put("code", entry.getKey());
            option.put("label", entry.getValue());
            return option;
        }).toList();
    }

    private void stampDecision(Agency agency) {
        if (agency.getFirstDecisionAt() == null) agency.setFirstDecisionAt(LocalDateTime.now());
    }

    private void note(User admin, Agency agency, String body) {
        notes.save(AgencyAdminNote.builder()
                .agency(agency)
                .authorUserId(admin.getId())
                .body(clip(body, 2000))
                .build());
    }

    private void audit(User admin, String action, Agency agency, String after) {
        auditEvents.save(AuditEvent.builder()
                .actorUserId(admin.getId())
                .actorRole(admin.getRole().name())
                .action(action)
                .subjectType("AGENCY")
                .subjectId(agency.getId())
                .agencyId(agency.getId())
                .afterJson(after == null ? null : clip(after, 4000))
                .build());
    }

    private void notifyOwner(Agency agency, String template, String dedupe, Map<String, String> payload) {
        User owner = members.findByAgencyIdAndStatus(agency.getId(), MemberStatus.ACTIVE).stream()
                .filter(member -> member.getRole() == AgencyRole.OWNER)
                .map(AgencyMember::getUser)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        notifyEmail(owner == null ? null : owner.getId(),
                owner != null && owner.getEmail() != null ? owner.getEmail() : agency.getPublicEmail(),
                template, dedupe, payload);
    }

    private void notifyEmail(Long userId, String email, String template, String dedupe, Map<String, String> payload) {
        if (outbox.findByDedupeKey(dedupe).isPresent()) return;
        Map<String, String> fields = new LinkedHashMap<>();
        if (payload != null) fields.putAll(payload);
        if (email != null) fields.putIfAbsent("email", email);
        outbox.save(NotificationOutbox.builder()
                .userId(userId)
                .template(template)
                .payloadJson(json(fields))
                .status(OutboxStatus.PENDING)
                .dedupeKey(clip(dedupe, 160))
                .nextAttemptAt(LocalDateTime.now())
                .build());
    }

    private void requireAdmin(User admin) {
        if (admin == null || admin.getRole() != User.UserRole.ADMIN) {
            throw new AccessDeniedException("You cannot do that");
        }
    }

    private Agency requireAgency(Long id) {
        return agencies.findById(id).orElseThrow(() -> new ResourceNotFoundException("Agency not found"));
    }

    private void requireStatus(Agency agency, AgencyStatus expected, String message) {
        if (agency.getStatus() != expected) throw new CodedException(409, "INVALID_STATUS", message);
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return null;
        try {
            return AgencyStatus.valueOf(status.trim().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException ex) {
            throw new CodedException(400, "INVALID_STATUS", "Unknown status");
        }
    }

    private String normalizeCompliance(String compliance) {
        if (compliance == null || compliance.isBlank() || "ALL".equalsIgnoreCase(compliance)) return null;
        String value = compliance.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ALL_VERIFIED", "MISSING", "EXPIRING").contains(value)) {
            throw new CodedException(400, "INVALID_FILTER", "Unknown compliance filter");
        }
        return value;
    }

    private String canonical(String value, List<String> allowed, String message) {
        if (value == null || value.isBlank()) return null;
        return allowed.stream()
                .filter(item -> item.equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new CodedException(422, "INVALID_FILTER", message));
    }

    private String uniqueSlug(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.length() > 50) base = base.substring(0, 50).replaceAll("-$", "");
        if (base.length() < 3) base = "agency";
        String slug = RESERVED.contains(base) ? base + "-tours" : base;
        int suffix = 2;
        while (agencies.existsBySlug(slug)) {
            slug = base + "-" + suffix++;
        }
        return slug;
    }

    private static String contactName(User user) {
        if (user == null) return null;
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isBlank() ? null : name;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String requiredText(String value, String message) {
        if (value == null || value.isBlank()) throw new CodedException(422, "NOTE_REQUIRED", message);
        return value.trim();
    }

    private static String clip(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String json(Map<String, String> fields) {
        StringBuilder builder = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            if (!first) builder.append(',');
            first = false;
            builder.append('"').append(escape(entry.getKey())).append("\":\"")
                    .append(escape(entry.getValue())).append('"');
        }
        builder.append('}');
        return clip(builder.toString(), 2000);
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    private static final class Indexes {
        private final Map<Long, List<AgencyDocument>> docs = new HashMap<>();
        private final Map<Long, List<AgencyMember>> members = new HashMap<>();
        private final Map<Long, List<Tour>> tours = new HashMap<>();
        private final Map<Long, double[]> ratingByTour = new HashMap<>();
    }
}
