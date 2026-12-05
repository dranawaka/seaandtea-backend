package com.seaandtea.repository;

import com.seaandtea.entity.AgencyVocabulary.CommissionScope;
import com.seaandtea.entity.CommissionRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommissionRuleRepository extends JpaRepository<CommissionRule, Long> {
    List<CommissionRule> findByAgencyIdOrderByEffectiveFromDesc(Long agencyId);
    List<CommissionRule> findByAgencyIdAndScopeAndSupersededAtIsNull(Long agencyId, CommissionScope scope);
}
