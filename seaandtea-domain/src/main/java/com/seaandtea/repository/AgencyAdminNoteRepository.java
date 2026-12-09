package com.seaandtea.repository;

import com.seaandtea.entity.AgencyAdminNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgencyAdminNoteRepository extends JpaRepository<AgencyAdminNote, Long> {
    List<AgencyAdminNote> findByAgencyIdOrderByCreatedAtAsc(Long agencyId);
}
