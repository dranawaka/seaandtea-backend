package com.seaandtea.repository;

import com.seaandtea.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {
    Page<AuditEvent> findByAgencyId(Long agencyId, Pageable pageable);
    Page<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, Long subjectId, Pageable pageable);
    List<AuditEvent> findByAction(String action);
    List<AuditEvent> findByActionAndCreatedAtAfter(String action, LocalDateTime createdAt);
    List<AuditEvent> findBySubjectTypeAndSubjectIdAndActionOrderByCreatedAtDesc(String subjectType, Long subjectId, String action);
}
