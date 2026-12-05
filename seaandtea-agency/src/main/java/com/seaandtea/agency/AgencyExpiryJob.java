package com.seaandtea.agency;

import com.seaandtea.entity.AgencyVocabulary.DocStatus;
import com.seaandtea.entity.AgencyVocabulary.InviteStatus;
import com.seaandtea.repository.AgencyDocumentRepository;
import com.seaandtea.repository.AgencyInviteRepository;
import com.seaandtea.repository.GuideLicenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class AgencyExpiryJob {

    private final AgencyInviteRepository invites;
    private final AgencyDocumentRepository documents;
    private final GuideLicenceRepository licences;

    @Scheduled(cron = "0 15 3 * * *")
    public void expire() {
        LocalDateTime now = LocalDateTime.now();
        invites.findByStatusAndExpiresAtBefore(InviteStatus.PENDING, now).forEach(invite -> {
            invite.setStatus(InviteStatus.EXPIRED);
            invites.save(invite);
        });
        LocalDate today = LocalDate.now();
        documents.findByStatusAndExpiresOnBefore(DocStatus.VERIFIED, today).forEach(document -> {
            document.setStatus(DocStatus.EXPIRED);
            documents.save(document);
        });
        licences.findByStatusAndExpiresOnBefore(DocStatus.VERIFIED, today).forEach(licence -> {
            licence.setStatus(DocStatus.EXPIRED);
            licences.save(licence);
        });
    }
}
