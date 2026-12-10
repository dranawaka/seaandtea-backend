package com.seaandtea.service;

import com.seaandtea.dto.AdminUserResponse;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final GuideRepository guideRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final MessageRepository messageRepository;
    private final PaymentRepository paymentRepository;
    private final TourRepository tourRepository;
    private final GuideSpecialtyRepository guideSpecialtyRepository;
    private final GuideLanguageRepository guideLanguageRepository;

    public Page<AdminUserResponse> listUsers(User.UserRole roleFilter, Boolean isActiveFilter, String rawQuery, Pageable pageable) {
        String trimmed = rawQuery == null ? "" : rawQuery.trim();
        boolean applySearch = !trimmed.isEmpty();
        long idExact = -1L;
        if (applySearch) {
            try {
                idExact = Long.parseLong(trimmed);
            } catch (NumberFormatException ignored) {
                idExact = -1L;
            }
        }
        Page<User> users = userRepository.findAllForAdmin(
                roleFilter,
                isActiveFilter,
                applySearch,
                applySearch ? toLikePattern(trimmed) : "%",
                idExact,
                pageable);
        List<Long> ids = users.getContent().stream().map(User::getId).toList();
        Map<Long, Guide> guidesByUserId = ids.isEmpty()
                ? Map.of()
                : guideRepository.findWithUserByUserIdIn(ids).stream()
                .collect(Collectors.toMap(guide -> guide.getUser().getId(), Function.identity(), (left, right) -> left));
        return users.map(user -> mapToAdminResponse(user, guidesByUserId.get(user.getId())));
    }

    public AdminUserResponse getUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        return mapToAdminResponse(user);
    }

    @Transactional
    public AdminUserResponse resetGuideVerification(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        Guide guide = guideRepository.findByUserId(id)
                .orElseThrow(() -> new IllegalArgumentException("Reset review is only available for guides"));
        guide.setVerificationStatus(Guide.VerificationStatus.PENDING);
        guideRepository.save(guide);
        user.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        User saved = userRepository.save(user);
        return mapToAdminResponse(saved, guide);
    }

    @Transactional
    public AdminUserResponse setAdminAccess(Long id, boolean admin) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (admin) {
            user.setRole(User.UserRole.ADMIN);
            return mapToAdminResponse(userRepository.save(user));
        }
        if (!User.UserRole.ADMIN.equals(user.getRole())) {
            throw new IllegalArgumentException("This account is not an admin");
        }
        User actor = currentUser();
        if (actor == null || id.equals(actor.getId())) {
            throw new IllegalArgumentException("You cannot remove your own admin access");
        }
        boolean hasGuideProfile = guideRepository.findByUserId(id).isPresent();
        user.setRole(hasGuideProfile ? User.UserRole.GUIDE : User.UserRole.USER);
        return mapToAdminResponse(userRepository.save(user));
    }

    @Transactional
    public AdminUserResponse banUser(Long id) {
        User user = requireMutableUser(id, "ban");
        user.setIsActive(false);
        User saved = userRepository.save(user);
        return mapToAdminResponse(saved);
    }

    @Transactional
    public AdminUserResponse unbanUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        user.setIsActive(true);
        User saved = userRepository.save(user);
        return mapToAdminResponse(saved);
    }

    @Transactional
    public void removeUser(Long id) {
        User user = requireMutableUser(id, "remove");

        Long userId = user.getId();
        Guide guide = guideRepository.findByUserId(userId).orElse(null);

        // 1. Messages where user is sender or receiver
        messageRepository.deleteBySenderIdOrReceiverId(userId);

        // 2. Reviews by tourist or by guide
        reviewRepository.deleteByTouristId(userId);
        if (guide != null) {
            reviewRepository.deleteByGuideId(guide.getId());
        }

        // 3. Bookings: collect unique ids, delete messages/payments then bookings
        Set<Long> bookingIds = new LinkedHashSet<>();
        bookingRepository.findByTouristId(userId).stream().map(com.seaandtea.entity.Booking::getId).forEach(bookingIds::add);
        if (guide != null) {
            bookingRepository.findByGuideId(guide.getId()).stream().map(com.seaandtea.entity.Booking::getId).forEach(bookingIds::add);
        }
        for (Long bid : bookingIds) {
            messageRepository.deleteByBookingId(bid);
            paymentRepository.deleteByBookingId(bid);
        }
        bookingRepository.deleteAllById(bookingIds);

        // 4. If guide: tours (cascade deletes tour images), then specialties/languages, then guide
        if (guide != null) {
            Long guideId = guide.getId();
            List<com.seaandtea.entity.Tour> tours = tourRepository.findAllByGuideIdOrderByCreatedAtDesc(guideId);
            tourRepository.deleteAll(tours);
            guideSpecialtyRepository.deleteByGuideId(guideId);
            guideLanguageRepository.deleteByGuideId(guideId);
            guideRepository.delete(guide);
        }

        // 5. User
        userRepository.delete(user);
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User actor) {
            return actor;
        }
        return null;
    }

    private User requireMutableUser(Long id, String action) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (User.UserRole.ADMIN.equals(user.getRole())) {
            throw new IllegalArgumentException("Cannot " + action + " an admin user");
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof User actor
                && id.equals(actor.getId())) {
            throw new IllegalArgumentException("You cannot " + action + " your own account");
        }
        return user;
    }

    private static String toLikePattern(String raw) {
        String escaped = raw.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private AdminUserResponse mapToAdminResponse(User user) {
        return mapToAdminResponse(user, guideRepository.findByUserId(user.getId()).orElse(null));
    }

    private AdminUserResponse mapToAdminResponse(User user, Guide guide) {
        AdminUserResponse.GuideSummary guideSummary = null;
        if (guide != null) {
            Guide g = guide;
            guideSummary = AdminUserResponse.GuideSummary.builder()
                    .guideId(g.getId())
                    .verificationStatus(g.getVerificationStatus() != null ? g.getVerificationStatus().name() : null)
                    .isAvailable(g.getIsAvailable())
                    .totalTours(g.getTotalTours() != null ? g.getTotalTours() : 0)
                    .averageRating(g.getAverageRating() != null ? g.getAverageRating() : BigDecimal.ZERO)
                    .totalReviews(g.getTotalReviews() != null ? g.getTotalReviews() : 0)
                    .build();
        }
        return AdminUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phone(user.getPhone())
                .dateOfBirth(user.getDateOfBirth())
                .nationality(user.getNationality())
                .profilePictureUrl(user.getProfilePictureUrl())
                .isVerified(user.getIsVerified())
                .isActive(user.getIsActive())
                .role(user.getRole())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .guideSummary(guideSummary)
                .build();
    }
}
