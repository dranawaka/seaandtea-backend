package com.seaandtea.repository;

import com.seaandtea.entity.AgencyDocument;
import com.seaandtea.entity.AgencyVocabulary.DocStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AgencyDocumentRepository extends JpaRepository<AgencyDocument, Long> {
    List<AgencyDocument> findByAgencyId(Long agencyId);
    List<AgencyDocument> findByAgencyIdIn(Collection<Long> agencyIds);
    List<AgencyDocument> findByStatus(DocStatus status);
    List<AgencyDocument> findByStatusAndExpiresOnBefore(DocStatus status, LocalDate date);
    List<AgencyDocument> findByStatusAndExpiresOnLessThanEqual(DocStatus status, LocalDate date);
    List<AgencyDocument> findByStatusAndExpiresOnBetween(DocStatus status, LocalDate start, LocalDate end);
}
