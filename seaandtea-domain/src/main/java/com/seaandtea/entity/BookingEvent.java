package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "booking_event")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "booking_id", nullable = false)
    private Long bookingId;
    @Column(nullable = false, length = 40)
    private String type;
    @Column(name = "actor_user_id")
    private Long actorUserId;
    @Column(name = "actor_role")
    private String actorRole;
    @Column(name = "from_status")
    private String fromStatus;
    @Column(name = "to_status")
    private String toStatus;
    @Column(name = "payload_json", length = 2000)
    private String payloadJson;
    @Column(length = 20)
    private String visibility;
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
