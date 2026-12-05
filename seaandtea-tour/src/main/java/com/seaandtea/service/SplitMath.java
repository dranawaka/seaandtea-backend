package com.seaandtea.service;

import com.seaandtea.entity.AgencyVocabulary.CommissionType;
import com.seaandtea.entity.AgencyVocabulary.PayeeType;
import com.seaandtea.entity.AgencyVocabulary.RuleSource;
import com.seaandtea.entity.CommissionRule;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class SplitMath {

    private SplitMath() {
    }

    public record Result(
            BigDecimal gross,
            int platformFeeBps,
            BigDecimal platformFee,
            BigDecimal agencyAmount,
            BigDecimal guideAmount,
            Long ruleId,
            RuleSource ruleSource,
            PayeeType payeeType
    ) {
    }

    public static Result compute(BigDecimal gross, int platformFeeBps, CommissionRule rule, boolean hasAgency, Long agencyId, Long guideId) {
        BigDecimal safeGross = gross == null ? BigDecimal.ZERO : gross.setScale(2, RoundingMode.HALF_UP);
        BigDecimal platformFee = safeGross.multiply(BigDecimal.valueOf(platformFeeBps))
                .divide(BigDecimal.valueOf(10_000), 2, RoundingMode.HALF_UP);
        BigDecimal net = safeGross.subtract(platformFee);
        BigDecimal agencyAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Long ruleId = null;
        RuleSource source = RuleSource.NONE;
        if (hasAgency && rule != null) {
            ruleId = rule.getId();
            source = switch (rule.getScope()) {
                case TOUR -> RuleSource.TOUR;
                case MEMBER -> RuleSource.MEMBER;
                case AGENCY_DEFAULT -> RuleSource.AGENCY_DEFAULT;
            };
            if (rule.getType() == CommissionType.PERCENT_BPS && rule.getValueBps() != null) {
                agencyAmount = net.multiply(BigDecimal.valueOf(rule.getValueBps()))
                        .divide(BigDecimal.valueOf(10_000), 2, RoundingMode.HALF_UP);
            } else if (rule.getType() == CommissionType.FIXED_PER_BOOKING && rule.getFixedAmount() != null) {
                agencyAmount = rule.getFixedAmount().min(net).setScale(2, RoundingMode.HALF_UP);
            }
        }
        BigDecimal guideAmount = net.subtract(agencyAmount).setScale(2, RoundingMode.HALF_UP);
        PayeeType payee = hasAgency ? PayeeType.AGENCY : PayeeType.GUIDE;
        return new Result(safeGross, platformFeeBps, platformFee, agencyAmount, guideAmount, ruleId, source, payee);
    }
}
