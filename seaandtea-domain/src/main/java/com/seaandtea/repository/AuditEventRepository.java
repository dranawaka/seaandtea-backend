package com.seaandtea.repository;

import com.seaandtea.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
    Page<AuditEvent> findByAgencyId(Long agencyId, Pageable pageable);
    Page<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, Long subjectId, Pageable pageable);
}
