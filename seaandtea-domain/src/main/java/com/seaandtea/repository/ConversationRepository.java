package com.seaandtea.repository;

import com.seaandtea.entity.Conversation;
import com.seaandtea.entity.EnquiryVocabulary.ConversationType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    Optional<Conversation> findByBookingId(Long bookingId);

    Optional<Conversation> findByTypeAndTravellerUserIdAndProviderTypeAndProviderId(
            ConversationType type,
            Long travellerUserId,
            com.seaandtea.entity.EnquiryVocabulary.ProviderType providerType,
            Long providerId);

    List<Conversation> findByTravellerUserIdOrderByLastActivityAtDesc(Long travellerUserId);

    List<Conversation> findByAgencyIdOrderByLastActivityAtDesc(Long agencyId);

    List<Conversation> findByProviderUserIdOrderByLastActivityAtDesc(Long providerUserId);
}
