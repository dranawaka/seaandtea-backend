package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "chat_rate_bucket")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRateBucket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "bucket_key", length = 120)
    private String bucketKey;
    @Column(name = "window_start")
    private LocalDateTime windowStart;
    @Column(name = "hit_count")
    private Integer hitCount;
}
