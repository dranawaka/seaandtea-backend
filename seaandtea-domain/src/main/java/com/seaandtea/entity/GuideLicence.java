package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "guide_licence")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GuideLicence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guide_profile_id")
    private Guide guide;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GuideLicenceCategory category;

    @Column(name = "licence_number")
    private String licenceNumber;

    @Column(name = "issued_on")
    private LocalDate issuedOn;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "area_or_site")
    private String areaOrSite;

    @Column(name = "show_number_publicly")
    @Builder.Default
    private Boolean showNumberPublicly = false;

    @Column(name = "file_url")
    private String fileUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocStatus status;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "reject_reason")
    private String rejectReason;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        if (status == null) status = DocStatus.PENDING;
        if (showNumberPublicly == null) showNumberPublicly = false;
    }
}
