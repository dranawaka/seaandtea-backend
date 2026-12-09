package com.seaandtea.agency;

import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyDocument;
import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AgencyDocType;
import com.seaandtea.entity.AgencyVocabulary.AgencyRole;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.AgencyVocabulary.DocStatus;
import com.seaandtea.entity.AgencyVocabulary.InviteStatus;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import com.seaandtea.entity.EnquiryVocabulary.OutboxStatus;
import com.seaandtea.entity.NotificationOutbox;
import com.seaandtea.entity.User;
import com.seaandtea.repository.AgencyDocumentRepository;
import com.seaandtea.repository.AgencyInviteRepository;
import com.seaandtea.repository.AgencyMemberRepository;
import com.seaandtea.repository.AgencyRepository;
import com.seaandtea.repository.GuideLicenceRepository;
import com.seaandtea.repository.NotificationOutboxRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class AgencyExpiryJob {

    private final AgencyInviteRepository invites;
    private final AgencyDocumentRepository documents;
    private final GuideLicenceRepository licences;
    private final AgencyRepository agencies;
    private final AgencyMemberRepository members;
    private final UserRepository users;
    private final NotificationOutboxRepository outbox;

    @Transactional
    @Scheduled(cron = "0 15 3 * * *")
    public void expire() {
        LocalDateTime now = LocalDateTime.now();
        invites.findByStatusAndExpiresAtBefore(InviteStatus.PENDING, now).forEach(invite -> {
            invite.setStatus(InviteStatus.EXPIRED);
            invites.save(invite);
        });
        LocalDate today = LocalDate.now();
        documents.findByStatusAndExpiresOnLessThanEqual(DocStatus.VERIFIED, today).forEach(document -> {
            document.setStatus(DocStatus.EXPIRED);
            documents.save(document);
            flagOverdue(document, today);
        });
        documents.findByStatusAndExpiresOnBetween(DocStatus.VERIFIED, today.plusDays(1), today.plusDays(30))
                .forEach(this::remind);
        licences.findByStatusAndExpiresOnBefore(DocStatus.VERIFIED, today).forEach(licence -> {
            licence.setStatus(DocStatus.EXPIRED);
            licences.save(licence);
        });
    }

    private void flagOverdue(AgencyDocument document, LocalDate today) {
        if (!isCredential(document) || document.getExpiresOn() == null || document.getExpiresOn().isAfter(today)) return;
        Agency agency = document.getAgency();
        if (agency == null || agency.getStatus() != AgencyStatus.VERIFIED) return;
        agency.setComplianceOverdue(true);
        agencies.save(agency);
        String key = "AGENCY_OVERDUE:" + agency.getId() + ":" + document.getId();
        List<User> admins = users.findAllForAdmin(User.UserRole.ADMIN, true, false, "", 0L, PageRequest.of(0, 100)).getContent();
        for (User admin : admins) {
            enqueue(admin.getId(), admin.getEmail(), "AGENCY_EXPIRY_ADMIN", key + ":" + admin.getId(), Map.of(
                    "agency", agency.getName(),
                    "document", document.getType().name(),
                    "expiresOn", document.getExpiresOn().toString()));
        }
    }

    private void remind(AgencyDocument document) {
        if (!isCredential(document) || document.getExpiresOn() == null) return;
        Agency agency = document.getAgency();
        if (agency == null || agency.getStatus() != AgencyStatus.VERIFIED) return;
        User owner = members.findByAgencyIdAndStatus(agency.getId(), MemberStatus.ACTIVE).stream()
                .filter(member -> member.getRole() == AgencyRole.OWNER)
                .map(AgencyMember::getUser)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        enqueue(owner == null ? null : owner.getId(),
                owner != null && owner.getEmail() != null ? owner.getEmail() : agency.getPublicEmail(),
                "AGENCY_EXPIRY_REMINDER",
                "AGENCY_EXPIRY:" + document.getId() + ":" + document.getExpiresOn(),
                Map.of("agency", agency.getName(), "document", document.getType().name(), "expiresOn", document.getExpiresOn().toString()));
    }

    private static boolean isCredential(AgencyDocument document) {
        return document.getType() == AgencyDocType.SLTDA_REGISTRATION || document.getType() == AgencyDocType.INSURANCE;
    }

    private void enqueue(Long userId, String email, String template, String dedupe, Map<String, String> payload) {
        if (outbox.findByDedupeKey(dedupe).isPresent()) return;
        Map<String, String> fields = new LinkedHashMap<>(payload);
        if (email != null) fields.put("email", email);
        String json = json(fields);
        outbox.save(NotificationOutbox.builder()
                .userId(userId)
                .template(template)
                .payloadJson(json)
                .status(OutboxStatus.PENDING)
                .dedupeKey(dedupe.length() <= 160 ? dedupe : dedupe.substring(0, 160))
                .nextAttemptAt(LocalDateTime.now())
                .build());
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
        String text = builder.toString();
        return text.length() <= 2000 ? text : text.substring(0, 2000);
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
