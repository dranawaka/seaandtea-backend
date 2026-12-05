package com.seaandtea.repository;

import com.seaandtea.entity.AgencyVocabulary.DocStatus;
import com.seaandtea.entity.GuideLicence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface GuideLicenceRepository extends JpaRepository<GuideLicence, Long> {
    List<GuideLicence> findByGuideId(Long guideId);
    List<GuideLicence> findByStatus(DocStatus status);
    List<GuideLicence> findByStatusAndExpiresOnBefore(DocStatus status, LocalDate date);
}
