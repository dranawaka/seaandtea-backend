package com.seaandtea.repository;

import com.seaandtea.entity.PageViewDaily;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PageViewDailyRepository extends JpaRepository<PageViewDaily, Long> {

    Optional<PageViewDaily> findByPageTypeAndPageIdAndViewDateAndCountryCode(
            String pageType, Long pageId, LocalDate viewDate, String countryCode);

    List<PageViewDaily> findByViewDateGreaterThanEqual(LocalDate start);

    List<PageViewDaily> findByViewDateGreaterThanEqualAndViewDateLessThan(LocalDate start, LocalDate end);

    @Query("SELECT COALESCE(SUM(p.viewCount), 0) FROM PageViewDaily p WHERE p.pageType = :pageType AND p.pageId = :pageId")
    long sumByPageTypeAndPageId(@Param("pageType") String pageType, @Param("pageId") Long pageId);
}
