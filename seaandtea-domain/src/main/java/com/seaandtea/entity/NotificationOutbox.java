package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

import static com.seaandtea.entity.EnquiryVocabulary.OutboxStatus;

@Entity
@Table(name = "notification_outbox")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationOutbox {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "booking_id")
    private Long bookingId;
    @Column(name = "conversation_id")
    private Long conversationId;
    @Column(length = 20)
    private String template;
    @Column(name = "payload_json", length = 2000)
    private String payloadJson;
    @Enumerated(EnumType.STRING)
    private OutboxStatus status;
    @Builder.Default
    private Integer attempts = 0;
    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;
    @Column(name = "dedupe_key", length = 160)
    private String dedupeKey;
    @Column(name = "skip_reason", length = 40)
    private String skipReason;
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (attempts == null) attempts = 0;
        if (status == null) status = OutboxStatus.PENDING;
    }
}
