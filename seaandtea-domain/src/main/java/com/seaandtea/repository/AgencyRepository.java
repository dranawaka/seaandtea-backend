package com.seaandtea.repository;

import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AgencyRepository extends JpaRepository<Agency, Long> {
    Optional<Agency> findBySlug(String slug);
    boolean existsBySlug(String slug);
    Page<Agency> findByStatus(AgencyStatus status, Pageable pageable);
    Page<Agency> findByStatusAndNameContainingIgnoreCase(AgencyStatus status, String name, Pageable pageable);
}
