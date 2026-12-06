package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.*;

import static com.seaandtea.entity.EnquiryVocabulary.EmailMode;

@Entity
@Table(name = "notification_preference")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreference {
    @Id
    @Column(name = "user_id")
    private Long userId;
    @Enumerated(EnumType.STRING)
    @Column(name = "message_email_mode")
    @Builder.Default
    private EmailMode messageEmailMode = EmailMode.BATCHED;
    @Column(name = "show_read_receipts")
    @Builder.Default
    private Boolean showReadReceipts = true;
}
