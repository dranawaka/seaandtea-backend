package com.seaandtea.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "event_images")
@Getter
@Setter
public class EventImage extends ThingImageBase {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    /** How wide this photo is on the event page, as a percent of the column. The click view is always the whole photo. */
    @Column(name = "display_width")
    private Integer displayWidth = 100;

    @JsonIgnore
    public Event getEvent() {
        return event;
    }
}
