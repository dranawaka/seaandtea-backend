package com.seaandtea.repository;

import com.seaandtea.entity.ConversationReport;
import com.seaandtea.entity.EnquiryVocabulary.ReportStatus;
import com.seaandtea.entity.EnquiryVocabulary.ReportType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConversationReportRepository extends JpaRepository<ConversationReport, Long> {
    List<ConversationReport> findByStatusOrderByCreatedAtAsc(ReportStatus status);
    List<ConversationReport> findByConversationId(Long conversationId);
    long countByStatus(ReportStatus status);
    long countByTypeAndStatus(ReportType type, ReportStatus status);
}
