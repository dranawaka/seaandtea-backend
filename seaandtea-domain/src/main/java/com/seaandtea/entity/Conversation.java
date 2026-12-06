package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

import static com.seaandtea.entity.EnquiryVocabulary.*;

@Entity
@Table(name = "conversation")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConversationType type;

    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "traveller_user_id", nullable = false)
    private Long travellerUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type")
    private ProviderType providerType;

    @Column(name = "provider_id")
    private Long providerId;

    @Column(name = "provider_user_id")
    private Long providerUserId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "assigned_user_id")
    private Long assignedUserId;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ConversationStatus status = ConversationStatus.OPEN;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "last_message_id")
    private Long lastMessageId;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @Column(name = "last_activity_at")
    private LocalDateTime lastActivityAt;

    @Column(name = "retention_hold_until")
    private LocalDateTime retentionHoldUntil;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (status == null) status = ConversationStatus.OPEN;
        if (lastActivityAt == null) lastActivityAt = createdAt;
    }
}
