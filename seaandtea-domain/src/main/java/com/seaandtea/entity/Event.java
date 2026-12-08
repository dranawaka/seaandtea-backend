package com.seaandtea.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "events", indexes = {
        @Index(name = "idx_events_status_destination", columnList = "status, destination_id")
})
@Getter
@Setter
public class Event extends ThingBase {

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private EventType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tradition tradition;

    @Enumerated(EnumType.STRING)
    @Column(name = "recurrence_type", nullable = false, length = 20)
    private RecurrenceType recurrenceType;

    @Column(name = "poya_name", length = 40)
    private String poyaName;

    @Column(name = "typical_start_month")
    private Integer typicalStartMonth;

    @Column(name = "typical_end_month")
    private Integer typicalEndMonth;

    @Column(name = "typical_duration_days")
    private Integer typicalDurationDays;

    @Column(name = "venue_name", length = 500)
    private String venueName;

    @Column(name = "venue_address", length = 500)
    private String venueAddress;

    @Column(name = "is_free")
    private Boolean free;

    @Column(name = "official_url", length = 1000)
    private String officialUrl;

    @Column(name = "etiquette_note", columnDefinition = "TEXT")
    private String etiquetteNote;

    @Column(name = "crowd_note", columnDefinition = "TEXT")
    private String crowdNote;

    @Column(name = "map_query", length = 500)
    private String mapQuery;

    @Column(length = 40)
    private String timezone = "Asia/Colombo";

    @Column(name = "island_wide")
    private Boolean islandWide;

    @Column(name = "organizer_name", length = 160)
    private String organizerName;

    @Column(name = "organizer_url", length = 1000)
    private String organizerUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "organizer_type", length = 40)
    private OrganizerType organizerType;

    @Column(name = "organizer_logo_url", length = 1000)
    private String organizerLogoUrl;

    @Column(name = "price_note", length = 300)
    private String priceNote;

    @Column(name = "price_from", precision = 12, scale = 2)
    private BigDecimal priceFrom;

    @Column(name = "price_currency", length = 3)
    private String priceCurrency;

    @Column(name = "hero_image_alt", length = 300)
    private String heroImageAlt;

    @Column(name = "hero_image_credit", length = 300)
    private String heroImageCredit;

    /** Horizontal crop anchor for the public cover, 0 (left) to 100 (right). */
    @Column(name = "hero_focus_x")
    private Integer heroFocusX = 50;

    /** Vertical crop anchor for the public cover, 0 (top) to 100 (bottom). */
    @Column(name = "hero_focus_y")
    private Integer heroFocusY = 50;

    @ElementCollection
    @CollectionTable(name = "event_tags", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "tag", nullable = false, length = 30)
    private Set<String> tags = new LinkedHashSet<>();

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("year ASC")
    private List<EventOccurrence> occurrences = new ArrayList<>();

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EventSource> sources = new ArrayList<>();

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<EventImage> images = new ArrayList<>();
}
