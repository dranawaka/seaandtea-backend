package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "report_excerpt")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportExcerpt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "report_id", nullable = false)
    private Long reportId;
    @Column(name = "message_id")
    private Long messageId;
    @Column(name = "sender_user_id")
    private Long senderUserId;
    @Column(name = "body_snapshot", length = 4000)
    private String bodySnapshot;
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
