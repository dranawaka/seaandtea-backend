package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "commission_rule", indexes = {
        @Index(name = "idx_commission_rule_lookup", columnList = "agency_id,scope,effective_from")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommissionRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agency_id")
    private Agency agency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CommissionScope scope;

    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "tour_id")
    private Long tourId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CommissionType type;

    @Column(name = "value_bps")
    private Integer valueBps;

    @Column(name = "fixed_amount")
    private BigDecimal fixedAmount;

    private String currency;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "created_by_user_id")
    private Long createdByUserId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "superseded_at")
    private LocalDateTime supersededAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
