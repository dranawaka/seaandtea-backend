package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

import static com.seaandtea.entity.EnquiryVocabulary.ReportStatus;
import static com.seaandtea.entity.EnquiryVocabulary.ReportType;

@Entity
@Table(name = "conversation_report")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;
    @Column(name = "booking_id")
    private Long bookingId;
    @Column(name = "message_id")
    private Long messageId;
    @Column(name = "reported_by")
    private Long reportedBy;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportType type;
    @Column(length = 1000)
    private String description;
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ReportStatus status = ReportStatus.OPEN;
    @Column(name = "resolution_code")
    private String resolutionCode;
    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;
    @Column(name = "resolved_by")
    private Long resolvedBy;
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
        if (status == null) status = ReportStatus.OPEN;
    }
}
