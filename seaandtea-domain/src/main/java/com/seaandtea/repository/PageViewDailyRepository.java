package com.seaandtea.repository;

import com.seaandtea.entity.PageViewDaily;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PageViewDailyRepository extends JpaRepository<PageViewDaily, Long> {

    Optional<PageViewDaily> findByPageTypeAndPageIdAndViewDateAndCountryCode(
            String pageType, Long pageId, LocalDate viewDate, String countryCode);

    List<PageViewDaily> findByViewDateGreaterThanEqual(LocalDate start);
}
