package com.seaandtea.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(
        name = "page_view_daily",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_page_view_daily",
                columnNames = {"page_type", "page_id", "view_date", "country_code"}
        )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageViewDaily {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "page_type", nullable = false, length = 16)
    private String pageType;

    @Column(name = "page_id", nullable = false)
    private Long pageId;

    @Column(name = "view_date", nullable = false)
    private LocalDate viewDate;

    @Column(name = "country_code", nullable = false, length = 2)
    @Builder.Default
    private String countryCode = "";

    @Column(name = "view_count", nullable = false)
    @Builder.Default
    private long viewCount = 0L;
}
