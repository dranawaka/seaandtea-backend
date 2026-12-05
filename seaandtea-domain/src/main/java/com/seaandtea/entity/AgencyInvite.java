package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "agency_invite", indexes = {
        @Index(name = "idx_agency_invite_token", columnList = "token_hash")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgencyInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agency_id")
    private Agency agency;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgencyRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_commission_type")
    private CommissionType proposedCommissionType;

    @Column(name = "proposed_commission_bps")
    private Integer proposedCommissionBps;

    @Column(length = 300)
    private String note;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InviteStatus status;

    @Column(name = "invited_by_user_id")
    private Long invitedByUserId;

    @Column(name = "invited_user_id")
    private Long invitedUserId;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "accepted_by_user_id")
    private Long acceptedByUserId;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
