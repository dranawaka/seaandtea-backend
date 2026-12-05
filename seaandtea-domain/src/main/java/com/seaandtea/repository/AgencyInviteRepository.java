package com.seaandtea.repository;

import com.seaandtea.entity.AgencyInvite;
import com.seaandtea.entity.AgencyVocabulary.InviteStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AgencyInviteRepository extends JpaRepository<AgencyInvite, Long> {
    Optional<AgencyInvite> findByTokenHash(String tokenHash);
    Optional<AgencyInvite> findByAgencyIdAndEmailAndStatus(Long agencyId, String email, InviteStatus status);
    List<AgencyInvite> findByEmailIgnoreCaseAndStatus(String email, InviteStatus status);
    List<AgencyInvite> findByAgencyIdAndStatus(Long agencyId, InviteStatus status);
    long countByAgencyIdAndCreatedAtAfter(Long agencyId, LocalDateTime after);
    List<AgencyInvite> findByStatusAndExpiresAtBefore(InviteStatus status, LocalDateTime before);
}
