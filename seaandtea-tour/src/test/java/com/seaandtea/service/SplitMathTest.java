package com.seaandtea.service;

import com.seaandtea.entity.AgencyVocabulary.CommissionScope;
import com.seaandtea.entity.AgencyVocabulary.CommissionType;
import com.seaandtea.entity.AgencyVocabulary.RuleSource;
import com.seaandtea.entity.CommissionRule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SplitMathTest {

    @Test
    void remainderGoesToTheGuideAndSoloKeepsTheGross() {
        SplitMath.Result solo = SplitMath.compute(new BigDecimal("100.00"), 0, null, false, null, 4L);
        assertEquals(new BigDecimal("100.00"), solo.guideAmount());
        assertEquals(new BigDecimal("0.00"), solo.agencyAmount());
        assertEquals(0, solo.platformFee().add(solo.agencyAmount()).add(solo.guideAmount()).compareTo(solo.gross()));

        CommissionRule rule = CommissionRule.builder()
                .id(9L)
                .scope(CommissionScope.TOUR)
                .type(CommissionType.PERCENT_BPS)
                .valueBps(1500)
                .build();
        SplitMath.Result shared = SplitMath.compute(new BigDecimal("10.01"), 0, rule, true, 1L, 4L);
        assertEquals(RuleSource.TOUR, shared.ruleSource());
        assertEquals(0, shared.platformFee().add(shared.agencyAmount()).add(shared.guideAmount()).compareTo(shared.gross()));
    }
}
