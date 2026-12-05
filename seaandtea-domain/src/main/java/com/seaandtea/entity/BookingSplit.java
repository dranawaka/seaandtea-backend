package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static com.seaandtea.entity.AgencyVocabulary.*;

@Entity
@Table(name = "booking_split")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingSplit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "gross_amount", nullable = false)
    private BigDecimal grossAmount;

    @Column(name = "platform_fee_bps", nullable = false)
    private Integer platformFeeBps;

    @Column(name = "platform_fee_amount", nullable = false)
    private BigDecimal platformFeeAmount;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "agency_amount", nullable = false)
    private BigDecimal agencyAmount;

    @Column(name = "guide_profile_id")
    private Long guideProfileId;

    @Column(name = "guide_amount", nullable = false)
    private BigDecimal guideAmount;

    @Column(name = "rule_id")
    private Long ruleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_source")
    private RuleSource ruleSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "payee_type")
    private PayeeType payeeType;

    @Column(name = "payee_id")
    private Long payeeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SplitStatus status;

    @Column(name = "computed_at")
    private LocalDateTime computedAt;

    @Column(nullable = false)
    private Integer version;
}
