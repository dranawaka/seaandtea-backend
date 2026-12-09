package com.seaandtea.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "traffic_presence")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrafficPresence {

    @Id
    @Column(name = "visitor_key", nullable = false, length = 36)
    private String visitorKey;

    @Column(nullable = false, length = 300)
    private String path;

    @Column(name = "page_type", length = 16)
    private String pageType;

    @Column(name = "page_id")
    private Long pageId;

    @Column(name = "country_code", length = 2)
    private String countryCode;

    @Column(length = 120)
    private String city;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "last_seen", nullable = false)
    private LocalDateTime lastSeen;
}
