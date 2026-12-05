package com.seaandtea.service;

import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.CommissionScope;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import com.seaandtea.entity.AgencyVocabulary.PayeeType;
import com.seaandtea.entity.AgencyVocabulary.SplitStatus;
import com.seaandtea.entity.Booking;
import com.seaandtea.entity.BookingSplit;
import com.seaandtea.entity.CommissionRule;
import com.seaandtea.repository.AgencyMemberRepository;
import com.seaandtea.repository.BookingSplitRepository;
import com.seaandtea.repository.CommissionRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SplitRecorder {

    private final BookingSplitRepository bookingSplitRepository;
    private final CommissionRuleRepository commissionRuleRepository;
    private final AgencyMemberRepository agencyMemberRepository;

    @Value("${bookings.platform-fee-bps:0}")
    private int platformFeeBps;

    @Transactional
    public BookingSplit recordConfirmed(Booking booking) {
        var existing = bookingSplitRepository.findFirstByBookingIdOrderByVersionDesc(booking.getId());
        if (existing.isPresent() && existing.get().getStatus() == SplitStatus.CONFIRMED) {
            return existing.get();
        }
        Long agencyId = booking.getAgency() == null ? null : booking.getAgency().getId();
        CommissionRule rule = agencyId == null ? null : resolve(agencyId, booking);
        Long guideId = booking.getGuide() == null ? null : booking.getGuide().getId();
        SplitMath.Result math = SplitMath.compute(
                booking.getTotalAmount(), platformFeeBps, rule, agencyId != null, agencyId, guideId);
        int version = existing.map(split -> split.getVersion() + 1).orElse(1);
        BookingSplit split = BookingSplit.builder()
                .bookingId(booking.getId())
                .currency("USD")
                .grossAmount(math.gross())
                .platformFeeBps(math.platformFeeBps())
                .platformFeeAmount(math.platformFee())
                .agencyId(agencyId)
                .agencyAmount(math.agencyAmount())
                .guideProfileId(guideId)
                .guideAmount(math.guideAmount())
                .ruleId(math.ruleId())
                .ruleSource(math.ruleSource())
                .payeeType(math.payeeType())
                .payeeId(math.payeeType() == PayeeType.AGENCY ? agencyId : guideId)
                .status(SplitStatus.CONFIRMED)
                .computedAt(LocalDateTime.now())
                .version(version)
                .build();
        return bookingSplitRepository.save(split);
    }

    @Transactional
    public void voidLatest(Long bookingId) {
        bookingSplitRepository.findFirstByBookingIdOrderByVersionDesc(bookingId).ifPresent(split -> {
            split.setStatus(SplitStatus.VOID);
            bookingSplitRepository.save(split);
        });
    }

    private CommissionRule resolve(Long agencyId, Booking booking) {
        LocalDate on = booking.getBookingDate() == null ? LocalDate.now() : booking.getBookingDate();
        List<CommissionRule> rules = commissionRuleRepository.findByAgencyIdOrderByEffectiveFromDesc(agencyId);
        Long tourId = booking.getTour() == null ? null : booking.getTour().getId();
        CommissionRule tour = match(rules, CommissionScope.TOUR, on, rule -> tourId != null && tourId.equals(rule.getTourId()));
        if (tour != null) return tour;
        Long memberId = memberId(agencyId, booking);
        CommissionRule member = match(rules, CommissionScope.MEMBER, on, rule -> memberId != null && memberId.equals(rule.getMemberId()));
        if (member != null) return member;
        return match(rules, CommissionScope.AGENCY_DEFAULT, on, rule -> true);
    }

    private Long memberId(Long agencyId, Booking booking) {
        if (booking.getGuide() == null || booking.getGuide().getUser() == null || agencyMemberRepository == null) {
            return null;
        }
        return agencyMemberRepository.findByUserIdAndStatus(booking.getGuide().getUser().getId(), MemberStatus.ACTIVE)
                .filter(member -> member.getAgency() != null && agencyId.equals(member.getAgency().getId()))
                .map(AgencyMember::getId)
                .orElse(null);
    }

    private CommissionRule match(List<CommissionRule> rules, CommissionScope scope, LocalDate on, java.util.function.Predicate<CommissionRule> extra) {
        return rules.stream()
                .filter(rule -> rule.getScope() == scope)
                .filter(rule -> rule.getSupersededAt() == null)
                .filter(rule -> rule.getEffectiveFrom() != null && !rule.getEffectiveFrom().isAfter(on))
                .filter(extra)
                .max(Comparator.comparing(CommissionRule::getEffectiveFrom))
                .orElse(null);
    }
}
