package com.seaandtea.repository;

import com.seaandtea.entity.AgencyVocabulary.FeeSubjectType;
import com.seaandtea.entity.ListingFee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ListingFeeRepository extends JpaRepository<ListingFee, Long> {
    Optional<ListingFee> findFirstBySubjectTypeAndSubjectIdOrderByIdDesc(FeeSubjectType subjectType, Long subjectId);
}
