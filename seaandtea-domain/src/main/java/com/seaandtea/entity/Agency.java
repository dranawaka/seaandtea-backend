package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "agency", indexes = {
        @Index(name = "idx_agency_slug", columnList = "slug", unique = true),
        @Index(name = "idx_agency_status", columnList = "status")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Agency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(name = "legal_name")
    private String legalName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgencyKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private AgencyStatus status = AgencyStatus.DRAFT;

    @Column(length = 140)
    private String tagline;

    @Column(length = 8000)
    private String description;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "cover_url")
    private String coverUrl;

    @Column(name = "public_email")
    private String publicEmail;

    @Column(name = "public_phone")
    private String publicPhone;

    @Column(name = "public_whatsapp")
    private String publicWhatsapp;

    private String website;

    @Column(name = "address_line")
    private String addressLine;

    private String city;
    private String district;

    @Column(name = "founded_year")
    private Integer foundedYear;

    @ElementCollection
    @CollectionTable(name = "agency_language", joinColumns = @JoinColumn(name = "agency_id"))
    @Column(name = "language")
    @Builder.Default
    private List<String> languages = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "agency_region", joinColumns = @JoinColumn(name = "agency_id"))
    @Column(name = "region")
    @Builder.Default
    private List<String> regions = new ArrayList<>();

    @Column(name = "owner_is_licensed_guide")
    private Boolean ownerIsLicensedGuide;

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_mode")
    @Builder.Default
    private AssignmentMode assignmentMode = AssignmentMode.GUIDE_MUST_ACCEPT;

    @Column(name = "allow_member_personal_tours")
    @Builder.Default
    private Boolean allowMemberPersonalTours = true;

    @Column(name = "show_team_publicly")
    @Builder.Default
    private Boolean showTeamPublicly = true;

    @Column(name = "show_licence_badge")
    @Builder.Default
    private Boolean showLicenceBadge = true;

    @Column(name = "default_response_hours")
    private Integer defaultResponseHours;

    @Builder.Default
    private String timezone = "Asia/Colombo";

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "verified_by")
    private Long verifiedBy;

    @Column(length = 80)
    private String specialty;

    @Column(name = "platform_commission_bps")
    private Integer platformCommissionBps;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "first_decision_at")
    private LocalDateTime firstDecisionAt;

    @Column(name = "sla_paused_at")
    private LocalDateTime slaPausedAt;

    @Column(name = "changes_requested_note", length = 1000)
    private String changesRequestedNote;

    @Column(name = "compliance_overdue")
    @Builder.Default
    private Boolean complianceOverdue = false;

    @Column(name = "rejection_code", length = 60)
    private String rejectionCode;

    @Column(name = "rejected_reason")
    private String rejectedReason;

    @Column(name = "suspension_code", length = 60)
    private String suspensionCode;

    @Column(name = "suspended_reason")
    private String suspendedReason;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "created_by_user_id")
    private Long createdByUserId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (status == null) status = AgencyStatus.DRAFT;
        if (timezone == null) timezone = "Asia/Colombo";
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
