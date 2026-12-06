package com.seaandtea.service;

import com.seaandtea.dto.AdminStatisticsResponse;
import com.seaandtea.enquiry.EnquiryFunnel;
import com.seaandtea.entity.Guide;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminStatisticsService {

    private final UserRepository userRepository;
    private final GuideRepository guideRepository;
    private final BookingRepository bookingRepository;
    private final ObjectProvider<EnquiryFunnel> funnel;

    @Transactional(readOnly = true)
    public AdminStatisticsResponse getStatistics() {
        EnquiryFunnel stats = funnel.getIfAvailable();
        return AdminStatisticsResponse.builder()
                .totalUsers(userRepository.count())
                .verifiedGuides(guideRepository.countByVerificationStatus(Guide.VerificationStatus.VERIFIED))
                .pendingGuides(guideRepository.countByVerificationStatus(Guide.VerificationStatus.PENDING))
                .totalBookings(bookingRepository.count())
                .enquiriesPending(stats == null ? 0 : stats.pending())
                .enquiriesReplied(stats == null ? 0 : stats.replied())
                .enquiriesArranged(stats == null ? 0 : stats.arranged())
                .enquiriesCompleted(stats == null ? 0 : stats.completed())
                .enquiriesNotProceeding(stats == null ? 0 : stats.notProceeding())
                .openReports(stats == null ? 0 : stats.openReports())
                .build();
    }
}
