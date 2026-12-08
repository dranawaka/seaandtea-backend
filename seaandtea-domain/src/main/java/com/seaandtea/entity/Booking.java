package com.seaandtea.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.List;

import static com.seaandtea.entity.AgencyVocabulary.AssignmentStatus;
import static com.seaandtea.entity.EnquiryVocabulary.ArrangedState;
import static com.seaandtea.entity.EnquiryVocabulary.BookingOrigin;
import static com.seaandtea.entity.EnquiryVocabulary.ClosedBy;
import static com.seaandtea.entity.EnquiryVocabulary.PaymentArrangement;
import static com.seaandtea.entity.EnquiryVocabulary.SourceChannel;

@Entity
@Table(name = "bookings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Booking {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tour_id", nullable = false)
    private Tour tour;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tourist_id", nullable = false)
    private User tourist;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guide_id", nullable = false)
    private Guide guide;
    
    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;
    
    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;
    
    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;
    
    @Column(name = "number_of_people", nullable = false)
    private Integer numberOfPeople;
    
    @Column(name = "total_amount", nullable = false)
    private BigDecimal totalAmount;
    
    @Enumerated(EnumType.STRING)
    private BookingStatus status = BookingStatus.PENDING;
    
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status")
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;
    
    @Column(name = "special_requests")
    private String specialRequests;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agency_id")
    private Agency agency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_guide_profile_id")
    private Guide assignedGuide;

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_status")
    private AssignmentStatus assignmentStatus;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Column(name = "assigned_by_user_id")
    private Long assignedByUserId;

    @Column(name = "assignment_responded_at")
    private LocalDateTime assignmentRespondedAt;

    @Column(name = "decline_reason")
    private String declineReason;

    @Column(name = "reference", length = 16)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_channel")
    private SourceChannel sourceChannel;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin")
    private BookingOrigin origin;

    @Column(name = "requested_at")
    private LocalDateTime requestedAt;

    @Column(name = "last_activity_at")
    private LocalDateTime lastActivityAt;

    @Column(name = "first_reply_at")
    private LocalDateTime firstReplyAt;

    @Column(name = "first_reply_by")
    private Long firstReplyBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "closed_by")
    private ClosedBy closedBy;

    @Column(name = "closed_reason_code")
    private String closedReasonCode;

    @Column(name = "closed_note", length = 500)
    private String closedNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "arranged_state")
    @Builder.Default
    private ArrangedState arrangedState = ArrangedState.NONE;

    @Column(name = "arranged_by_role")
    private String arrangedByRole;

    @Column(name = "arranged_at")
    private LocalDateTime arrangedAt;

    @Column(name = "arranged_confirmed_at")
    private LocalDateTime arrangedConfirmedAt;

    @Column(name = "arranged_date")
    private LocalDate arrangedDate;

    @Column(name = "arranged_note", length = 500)
    private String arrangedNote;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "completion_source")
    private String completionSource;

    private Integer adults;
    private Integer children;

    @Column(name = "children_ages", length = 80)
    private String childrenAges;

    @Column(name = "date_flexible")
    private Boolean dateFlexible;

    @Column(name = "alt_date")
    private LocalDate altDate;

    @Column(name = "pickup_location", length = 200)
    private String pickupLocation;

    @Column(name = "language_pref", length = 80)
    private String languagePref;

    @Column(name = "lead_traveller_name", length = 80)
    private String leadTravellerName;

    @Column(name = "spam_flag")
    private Boolean spamFlag;

    @Column(name = "disclaimer_version")
    private Integer disclaimerVersion;

    @Column(name = "thread_id")
    private Long threadId;

    @Column(name = "event_occurrence_id")
    private Long eventOccurrenceId;

    @Column(name = "agreed_total", precision = 12, scale = 2)
    private BigDecimal agreedTotal;

    @Column(name = "agreed_currency", length = 3)
    private String agreedCurrency;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_arrangement")
    @Builder.Default
    private PaymentArrangement paymentArrangement = PaymentArrangement.DIRECT;

    @Column(name = "payment_provider")
    private String paymentProvider;

    @Column(name = "payment_reference")
    private String paymentReference;

    @Version
    @Builder.Default
    private Long version = 0L;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Payment> payments;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (arrangedState == null) {
            arrangedState = ArrangedState.NONE;
        }
        if (paymentArrangement == null) {
            paymentArrangement = PaymentArrangement.DIRECT;
        }
        if (version == null) {
            version = 0L;
        }
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    public enum BookingStatus {
        PENDING, REPLIED, CONFIRMED, DECLINED, CANCELLED, COMPLETED
    }
    
    public enum PaymentStatus {
        PENDING, PAID, REFUNDED
    }
}

