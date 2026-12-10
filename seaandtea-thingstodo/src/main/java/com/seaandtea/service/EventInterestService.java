package com.seaandtea.service;

import com.seaandtea.config.CatalogCacheConfig;
import com.seaandtea.dto.ThingDtos.InterestResult;
import com.seaandtea.entity.Event;
import com.seaandtea.entity.EventInterest;
import com.seaandtea.entity.ThingStatus;
import com.seaandtea.entity.User;
import com.seaandtea.exception.CodedException;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.EventInterestRepository;
import com.seaandtea.repository.EventOccurrenceRepository;
import com.seaandtea.repository.EventRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class EventInterestService {

    private final EventRepository events;
    private final EventOccurrenceRepository occurrences;
    private final EventInterestRepository interests;
    private final UserRepository users;

    @CacheEvict(cacheNames = CatalogCacheConfig.NAME, key = "T(com.seaandtea.config.CatalogKeys).event(#slug)")
    @Transactional
    public InterestResult save(String slug, Long occurrenceId, Authentication authentication) {
        User user = requireUser(authentication);
        Event event = published(slug);
        if (interests.findByEventIdAndUserId(event.getId(), user.getId()).isPresent()) {
            return result(true, event.getId());
        }
        long recent = interests.countByUserIdAndCreatedAtAfter(user.getId(), LocalDateTime.now().minusHours(1));
        if (recent >= 60) {
            throw new CodedException(429, "RATE_LIMIT", "Too many saves. Try again in an hour.");
        }
        EventInterest row = new EventInterest();
        row.setEvent(event);
        row.setUser(user);
        if (occurrenceId != null) {
            row.setOccurrence(occurrences.findById(occurrenceId)
                    .filter(item -> item.getEvent().getId().equals(event.getId()))
                    .orElseThrow(() -> new IllegalArgumentException("That date does not belong to this event")));
        }
        interests.save(row);
        return result(true, event.getId());
    }

    @CacheEvict(cacheNames = CatalogCacheConfig.NAME, key = "T(com.seaandtea.config.CatalogKeys).event(#slug)")
    @Transactional
    public InterestResult remove(String slug, Authentication authentication) {
        User user = requireUser(authentication);
        Event event = published(slug);
        interests.deleteByEventIdAndUserId(event.getId(), user.getId());
        return result(false, event.getId());
    }

    private InterestResult result(boolean saved, Long eventId) {
        long count = interests.countByEventId(eventId);
        return InterestResult.builder().saved(saved).count(count >= 5 ? (int) count : null).build();
    }

    private Event published(String slug) {
        return events.findBySlug(slug)
                .filter(event -> event.getStatus() == ThingStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Event", slug));
    }

    private User requireUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new CodedException(401, "UNAUTHENTICATED", "Sign in to save an event");
        }
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new CodedException(401, "UNAUTHENTICATED", "Sign in to save an event"));
    }
}
