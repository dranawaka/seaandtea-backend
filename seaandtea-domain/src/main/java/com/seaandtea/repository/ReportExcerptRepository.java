package com.seaandtea.repository;

import com.seaandtea.entity.ReportExcerpt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportExcerptRepository extends JpaRepository<ReportExcerpt, Long> {
    List<ReportExcerpt> findByReportIdOrderByIdAsc(Long reportId);
}
