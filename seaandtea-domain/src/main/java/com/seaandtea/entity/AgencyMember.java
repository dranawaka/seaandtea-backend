package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "agency_member", indexes = {
        @Index(name = "idx_agency_member_agency_status", columnList = "agency_id,status"),
        @Index(name = "idx_agency_member_user", columnList = "user_id")
}, uniqueConstraints = @UniqueConstraint(name = "uk_agency_member_active_user", columnNames = "active_user_key"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgencyMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agency_id")
    private Agency agency;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgencyRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private MemberKind kind = MemberKind.MEMBER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemberStatus status;

    @Column(name = "active_user_key")
    private String activeUserKey;

    @Column(name = "joined_at")
    private LocalDateTime joinedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "ended_reason")
    private String endedReason;

    @Column(name = "ended_by_user_id")
    private Long endedByUserId;

    @Column(name = "show_on_public_page")
    @Builder.Default
    private Boolean showOnPublicPage = true;

    @Column(name = "list_personal_tours_under_agency")
    @Builder.Default
    private Boolean listPersonalToursUnderAgency = false;

    @Column(length = 60)
    private String title;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        if (joinedAt == null && status == MemberStatus.ACTIVE) {
            joinedAt = createdAt;
        }
        refreshActiveKey();
    }

    @PreUpdate
    void onUpdate() {
        refreshActiveKey();
    }

    public void refreshActiveKey() {
        if (kind == MemberKind.MEMBER && status == MemberStatus.ACTIVE && user != null && user.getId() != null) {
            activeUserKey = String.valueOf(user.getId());
        } else {
            activeUserKey = null;
        }
    }
}
