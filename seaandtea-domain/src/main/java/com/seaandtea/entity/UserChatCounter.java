package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_chat_counter")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserChatCounter {
    @Id
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "flagged_count_7d")
    @Builder.Default
    private Integer flaggedCount7d = 0;
    @Column(name = "reports_against")
    @Builder.Default
    private Integer reportsAgainst = 0;
    @Column(name = "blocks_received")
    @Builder.Default
    private Integer blocksReceived = 0;
    @Column(name = "restricted_until")
    private LocalDateTime restrictedUntil;
}
