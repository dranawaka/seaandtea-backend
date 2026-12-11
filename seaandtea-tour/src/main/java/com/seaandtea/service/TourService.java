package com.seaandtea.service;

import com.seaandtea.dto.*;
import com.seaandtea.entity.*;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.entity.Tour.TourCategory;
import com.seaandtea.entity.User.UserRole;
import com.seaandtea.entity.AgencyVocabulary.FeeStatus;
import com.seaandtea.entity.AgencyVocabulary.FeeSubjectType;
import com.seaandtea.entity.ListingFee;
import com.seaandtea.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.persistence.Persistence;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourService {
    
    private final TourRepository tourRepository;
    private final TourImageRepository tourImageRepository;
    private final GuideRepository guideRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ListingFeeRepository listingFeeRepository;
    
    @Transactional
    public TourResponse createTour(TourCreateRequest request, String userEmail) {
        log.info("Creating tour for user: {}", userEmail);
        
        // Find the user and their guide profile
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        Guide guide = guideRepository.findByUserId(user.getId())
            .orElseThrow(() -> new RuntimeException("Guide profile not found"));
        
        // Create tour entity
        Tour tour = Tour.builder()
            .guide(guide)
            .title(request.getTitle())
            .description(request.getDescription())
            .category(request.getCategory())
            .destination(Destinations.canonical(request.getDestination()))
            .departureTime(LocalTime.of(9, 0))
            .durationHours(request.getDurationHours())
            .maxGroupSize(request.getMaxGroupSize())
            .pricePerPerson(request.getPricePerPerson())
            .instantBooking(request.getInstantBooking())
            .securePayment(request.getSecurePayment())
            .meetingPoint(request.getMeetingPoint())
            .cancellationPolicy(request.getCancellationPolicy())
            .isActive(canPublish(guide))
            .languages(request.getLanguages())
            .highlights(request.getHighlights())
            .includedItems(request.getIncludedItems())
            .excludedItems(request.getExcludedItems())
            .build();
        
        // Save tour
        tour = tourRepository.save(tour);
        
        // Handle images
        if (request.getImageUrls() != null && !request.getImageUrls().isEmpty()) {
            addImagesToTour(tour, request.getImageUrls(), request.getPrimaryImageIndex());
        }
        
        // Update guide total tours count (null-safe: DB may have NULL for existing rows)
        int currentTotal = guide.getTotalTours() != null ? guide.getTotalTours() : 0;
        guide.setTotalTours(currentTotal + 1);
        guideRepository.save(guide);
        
        log.info("Tour created successfully with ID: {}", tour.getId());
        return convertToTourResponse(tour);
    }
    
    @Transactional
    public TourResponse updateTour(Long tourId, TourUpdateRequest request, String userEmail) {
        log.info("Updating tour {} for user: {}", tourId, userEmail);
        
        Tour tour = tourRepository.findById(tourId)
            .orElseThrow(() -> new RuntimeException("Tour not found"));
        
        // Check if user owns the tour
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (!tour.getGuide().getUser().getId().equals(user.getId()) && 
            !user.getRole().equals(UserRole.ADMIN)) {
            throw new AccessDeniedException("You don't have permission to update this tour");
        }
        
        // Update fields if provided
        if (request.getTitle() != null) {
            tour.setTitle(request.getTitle());
        }
        if (request.getDescription() != null) {
            tour.setDescription(request.getDescription());
        }
        if (request.getCategory() != null) {
            tour.setCategory(request.getCategory());
        }
        if (request.getDestination() != null && !request.getDestination().isBlank()) {
            tour.setDestination(Destinations.canonical(request.getDestination()));
        }
        if (request.getDurationHours() != null) {
            tour.setDurationHours(request.getDurationHours());
        }
        if (request.getMaxGroupSize() != null) {
            tour.setMaxGroupSize(request.getMaxGroupSize());
        }
        if (request.getPricePerPerson() != null) {
            tour.setPricePerPerson(request.getPricePerPerson());
        }
        if (request.getInstantBooking() != null) {
            tour.setInstantBooking(request.getInstantBooking());
        }
        if (request.getSecurePayment() != null) {
            tour.setSecurePayment(request.getSecurePayment());
        }
        if (request.getMeetingPoint() != null) {
            tour.setMeetingPoint(request.getMeetingPoint());
        }
        if (request.getCancellationPolicy() != null) {
            tour.setCancellationPolicy(request.getCancellationPolicy());
        }
        if (request.getIsActive() != null) {
            boolean turningOn = Boolean.TRUE.equals(request.getIsActive());
            if (turningOn && !user.getRole().equals(UserRole.ADMIN) && !canPublish(tour.getGuide())) {
                throw new AccessDeniedException("This tour stays private until your profile is verified and the onboarding fee is paid.");
            }
            tour.setIsActive(request.getIsActive());
        }
        
        // Update JSON fields if provided
        if (request.getLanguages() != null) {
            tour.setLanguages(request.getLanguages().isEmpty() ? null : request.getLanguages());
        }
        if (request.getHighlights() != null) {
            tour.setHighlights(request.getHighlights().isEmpty() ? null : request.getHighlights());
        }
        if (request.getIncludedItems() != null) {
            tour.setIncludedItems(request.getIncludedItems().isEmpty() ? null : request.getIncludedItems());
        }
        if (request.getExcludedItems() != null) {
            tour.setExcludedItems(request.getExcludedItems().isEmpty() ? null : request.getExcludedItems());
        }
        
        // Handle image updates
        if (request.getImageUrls() != null) {
            // Remove existing images
            tourImageRepository.deleteByTourId(tourId);
            // Add new images
            if (!request.getImageUrls().isEmpty()) {
                addImagesToTour(tour, request.getImageUrls(), request.getPrimaryImageIndex());
            }
        }
        
        tour = tourRepository.save(tour);
        log.info("Tour {} updated successfully", tourId);
        return convertToTourResponse(tour);
    }
    
    @Transactional(readOnly = true)
    public TourResponse getTourById(Long tourId) {
        return getTourById(tourId, null);
    }

    @Transactional(readOnly = true)
    public TourResponse getTourById(Long tourId, String viewerEmail) {
        Tour tour = tourRepository.findById(tourId)
            .orElseThrow(() -> new RuntimeException("Tour not found"));
        boolean owner = canManageTour(tour, viewerEmail);
        if (!owner && (!Boolean.TRUE.equals(tour.getIsActive()) || !canPublish(tour.getGuide()))) {
            throw new RuntimeException("Tour not found");
        }
        return convertToTourResponse(tour);
    }

    @Transactional(readOnly = true)
    public boolean canManageTour(Long tourId, String viewerEmail) {
        return tourId != null && tourRepository.findById(tourId)
                .map(tour -> canManageTour(tour, viewerEmail))
                .orElse(false);
    }

    private boolean canManageTour(Tour tour, String viewerEmail) {
        if (viewerEmail == null || viewerEmail.isBlank() || "anonymousUser".equals(viewerEmail)) {
            return false;
        }
        User viewer = userRepository.findByEmail(viewerEmail).orElse(null);
        if (viewer == null || tour.getGuide() == null || tour.getGuide().getUser() == null) {
            return false;
        }
        return viewer.getRole() == UserRole.ADMIN
                || viewer.getId().equals(tour.getGuide().getUser().getId());
    }

    /** Public tours require an approved guide whose onboarding fee is paid or waived. */
    private boolean canPublish(Guide guide) {
        if (guide == null || guide.getVerificationStatus() != Guide.VerificationStatus.VERIFIED) {
            return false;
        }
        if (listingFeeRepository == null || guide.getId() == null) {
            return true;
        }
        var found = listingFeeRepository.findFirstBySubjectTypeAndSubjectIdOrderByIdDesc(FeeSubjectType.GUIDE, guide.getId());
        if (found == null || found.isEmpty()) {
            return true;
        }
        ListingFee fee = found.get();
        return fee.getStatus() == FeeStatus.PAID || fee.getStatus() == FeeStatus.WAIVED;
    }
    
    @Transactional(readOnly = true)
    public Page<TourListResponse> getToursWithFilters(TourFilterRequest filterRequest) {
        int page = filterRequest.getPage() == null ? 0 : Math.max(0, filterRequest.getPage());
        int size = filterRequest.getSize() == null ? 10 : Math.min(50, Math.max(1, filterRequest.getSize()));
        Pageable pageable = PageRequest.of(page, size);
        String searchTerm = filterRequest.getSearchTerm();
        if (searchTerm != null && searchTerm.isBlank()) {
            searchTerm = null;
        }

        Page<Tour> tours = tourRepository.searchMarketplace(
                filterRequest.getCategory(),
                filterRequest.getMinPrice(),
                filterRequest.getMaxPrice(),
                filterRequest.getMinDuration(),
                filterRequest.getMaxDuration(),
                searchTerm,
                filterRequest.getDestination(),
                filterRequest.getInstantBooking(),
                filterRequest.getSortBy(),
                filterRequest.getSortDirection(),
                pageable
        );

        return toListPage(tours);
    }
    
    @Transactional(readOnly = true)
    public List<TourResponse> getToursByGuide(Long guideId) {
        List<Tour> tours = tourRepository.findActiveByGuideIdWithImages(guideId);
        return tours.stream()
            .filter(tour -> canPublish(tour.getGuide()))
            .map(this::convertToTourResponse)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<TourListResponse> getGuideTourCards(Long guideId) {
        List<Tour> tours = tourRepository.findActiveByGuideIdWithImages(guideId).stream()
                .filter(tour -> canPublish(tour.getGuide()))
                .sorted(Comparator.comparing(Tour::getDurationHours, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Tour::getTitle, Comparator.nullsLast(String::compareToIgnoreCase)))
                .collect(Collectors.toList());
        return toListResponses(tours);
    }
    
    @Transactional(readOnly = true)
    public List<TourResponse> getMyTours(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Guide guide = guideRepository.findByUserId(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Guide profile not found"));
        
        List<Tour> tours = tourRepository.findAllByGuideIdOrderByCreatedAtDesc(guide.getId());
        return tours.stream()
            .map(this::convertToTourResponse)
            .collect(Collectors.toList());
    }
    
    @Transactional
    public void deleteTour(Long tourId, String userEmail) {
        Tour tour = tourRepository.findById(tourId)
            .orElseThrow(() -> new RuntimeException("Tour not found"));
        
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (!tour.getGuide().getUser().getId().equals(user.getId()) && 
            !user.getRole().equals(UserRole.ADMIN)) {
            throw new AccessDeniedException("You don't have permission to delete this tour");
        }
        
        // Soft delete - set as inactive
        tour.setIsActive(false);
        tourRepository.save(tour);
        
        log.info("Tour {} marked as inactive", tourId);
    }
    
    @Transactional
    public TourResponse addImageToTour(Long tourId, TourImageUploadRequest request, String userEmail) {
        Tour tour = tourRepository.findById(tourId)
            .orElseThrow(() -> new RuntimeException("Tour not found"));
        
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (!tour.getGuide().getUser().getId().equals(user.getId()) && 
            !user.getRole().equals(UserRole.ADMIN)) {
            throw new AccessDeniedException("You don't have permission to modify this tour");
        }
        
        // Check if image already exists
        if (tourImageRepository.existsByTourIdAndImageUrl(tourId, request.getImageUrl())) {
            throw new RuntimeException("Image already exists for this tour");
        }
        
        // If setting as primary, make all others non-primary
        if (request.getIsPrimary()) {
            tourImageRepository.setAllNonPrimaryForTour(tourId);
        }
        
        TourImage image = TourImage.builder()
            .tour(tour)
            .imageUrl(request.getImageUrl())
            .isPrimary(request.getIsPrimary())
            .altText(request.getAltText())
            .build();
        
        tourImageRepository.save(image);
        
        return convertToTourResponse(tour);
    }
    
    @Transactional
    public void removeImageFromTour(Long tourId, Long imageId, String userEmail) {
        Tour tour = tourRepository.findById(tourId)
            .orElseThrow(() -> new RuntimeException("Tour not found"));
        
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (!tour.getGuide().getUser().getId().equals(user.getId()) && 
            !user.getRole().equals(UserRole.ADMIN)) {
            throw new AccessDeniedException("You don't have permission to modify this tour");
        }
        
        TourImage image = tourImageRepository.findById(imageId)
            .orElseThrow(() -> new RuntimeException("Image not found"));
        
        if (!image.getTour().getId().equals(tourId)) {
            throw new RuntimeException("Image does not belong to this tour");
        }
        
        tourImageRepository.delete(image);
    }
    
    @Transactional(readOnly = true)
    public Page<TourListResponse> getPopularTours(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Tour> tours = tourRepository.findMostPopularActiveTours(pageable);
        return toListPage(tours);
    }
    
    @Transactional(readOnly = true)
    public Page<TourListResponse> getToursByCategory(TourCategory category, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Tour> tours = tourRepository.findActiveByCategoryOrderByCreatedAtDesc(category, pageable);
        return toListPage(tours);
    }
    
    @Transactional(readOnly = true)
    public Map<String, Object> getTourStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        // Count by category
        Map<TourCategory, Long> categoryStats = new HashMap<>();
        for (TourCategory category : TourCategory.values()) {
            categoryStats.put(category, tourRepository.countActiveByCategory(category));
        }
        stats.put("categoryStats", categoryStats);
        
        // Total tours
        stats.put("totalActiveTours", tourRepository.count());
        
        return stats;
    }
    
    // Private helper methods
    
    private void addImagesToTour(Tour tour, List<String> imageUrls, Integer primaryIndex) {
        for (int i = 0; i < imageUrls.size(); i++) {
            TourImage image = TourImage.builder()
                .tour(tour)
                .imageUrl(imageUrls.get(i))
                .isPrimary(primaryIndex != null && primaryIndex == i)
                .build();
            tourImageRepository.save(image);
        }
    }
    
    @Transactional(readOnly = true)
    public List<TourListResponse> toListResponses(List<Tour> tours) {
        if (tours == null || tours.isEmpty()) {
            return List.of();
        }
        Map<Long, TourListStats> stats = reviewStats(tours);
        Map<Long, String> primaryImages = primaryImageUrls(tours);
        return tours.stream()
                .map(tour -> convertToTourListResponse(tour, stats, primaryImages))
                .collect(Collectors.toList());
    }

    private Page<TourListResponse> toListPage(Page<Tour> tours) {
        return new PageImpl<>(toListResponses(tours.getContent()), tours.getPageable(), tours.getTotalElements());
    }
    
    private TourResponse convertToTourResponse(Tour tour) {
        TourResponse.GuideBasicInfo guideInfo = TourResponse.GuideBasicInfo.builder()
            .id(tour.getGuide().getId())
            .userId(tour.getGuide().getUser().getId())
            .companyName(tour.getGuide().getCompanyName())
            .firstName(tour.getGuide().getUser().getFirstName())
            .lastName(tour.getGuide().getUser().getLastName())
            .profilePictureUrl(tour.getGuide().getUser().getProfilePictureUrl())
            .averageRating(tour.getGuide().getAverageRating())
            .totalTours(tour.getGuide().getTotalTours() != null ? tour.getGuide().getTotalTours() : 0)
            .isVerified(tour.getGuide().getVerificationStatus() == Guide.VerificationStatus.VERIFIED)
            .build();
        
        List<TourResponse.TourImageDto> imageDtos = new ArrayList<>();
        if (tour.getImages() != null) {
            imageDtos = tour.getImages().stream()
                .map(image -> TourResponse.TourImageDto.builder()
                    .id(image.getId())
                    .imageUrl(image.getImageUrl())
                    .isPrimary(image.getIsPrimary())
                    .altText(image.getAltText())
                    .createdAt(image.getCreatedAt())
                    .build())
                .collect(Collectors.toList());
        }
        
        return TourResponse.builder()
            .id(tour.getId())
            .title(tour.getTitle())
            .description(tour.getDescription())
            .category(tour.getCategory())
            .destination(tour.getDestination())
            .departureTime(tour.getDepartureTime())
            .durationHours(tour.getDurationHours())
            .maxGroupSize(tour.getMaxGroupSize())
            .pricePerPerson(tour.getPricePerPerson())
            .instantBooking(tour.getInstantBooking())
            .securePayment(tour.getSecurePayment())
            .languages(tour.getLanguages())
            .highlights(tour.getHighlights())
            .includedItems(tour.getIncludedItems())
            .excludedItems(tour.getExcludedItems())
            .meetingPoint(tour.getMeetingPoint())
            .cancellationPolicy(tour.getCancellationPolicy())
            .itinerary(tour.getItinerary())
            .isActive(tour.getIsActive())
            .createdAt(tour.getCreatedAt())
            .updatedAt(tour.getUpdatedAt())
            .guide(guideInfo)
            .images(imageDtos)
            .totalBookings(0L)
            .averageRating(getTourAverageRating(tour.getId()))
            .totalReviews(reviewRepository.countByTourId(tour.getId()))
            .build();
    }
    
    private boolean offersPickup(Tour tour) {
        StringBuilder text = new StringBuilder();
        if (tour.getMeetingPoint() != null) {
            text.append(tour.getMeetingPoint()).append(' ');
        }
        if (tour.getIncludedItems() != null) {
            tour.getIncludedItems().forEach(item -> text.append(item).append(' '));
        }
        if (tour.getHighlights() != null) {
            tour.getHighlights().forEach(item -> text.append(item).append(' '));
        }
        String lowered = text.toString().toLowerCase(Locale.ROOT);
        return lowered.contains("pickup")
                || lowered.contains("pick-up")
                || lowered.contains("pick up")
                || lowered.contains("hotel transfer");
    }

    private String guideLabel(Guide guide) {
        if (guide.getCompanyName() != null && !guide.getCompanyName().isBlank()) {
            return guide.getCompanyName();
        }
        String first = guide.getUser().getFirstName() == null ? "" : guide.getUser().getFirstName();
        String last = guide.getUser().getLastName() == null ? "" : guide.getUser().getLastName();
        return (first + " " + last).trim();
    }

    private BigDecimal getTourAverageRating(Long tourId) {
        Double avg = reviewRepository.getAverageRatingByTourId(tourId);
        return avg != null ? BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
    }

    private TourListResponse convertToTourListResponse(Tour tour, Map<Long, TourListStats> stats, Map<Long, String> primaryImages) {
        String primaryImageUrl = primaryImages.get(tour.getId());
        TourListStats stat = stats.getOrDefault(tour.getId(), TourListStats.EMPTY);
        
        String highlightsPreview = "";
        List<String> highlights = tour.getHighlights();
        if (highlights != null && !highlights.isEmpty()) {
            highlightsPreview = highlights.stream()
                .limit(3)
                .collect(Collectors.joining(", "));
        }

        String description = tour.getDescription() == null ? "" : tour.getDescription();
        if (description.length() > 150) {
            description = description.substring(0, 150) + "...";
        }
        
        return TourListResponse.builder()
            .id(tour.getId())
            .title(tour.getTitle())
            .description(description)
            .category(tour.getCategory())
            .destination(tour.getDestination())
            .departureTime(tour.getDepartureTime())
            .durationHours(tour.getDurationHours())
            .maxGroupSize(tour.getMaxGroupSize())
            .pricePerPerson(tour.getPricePerPerson())
            .instantBooking(tour.getInstantBooking())
            .pickupAvailable(offersPickup(tour))
            .primaryImageUrl(primaryImageUrl)
            .createdAt(tour.getCreatedAt())
            .guideName(guideLabel(tour.getGuide()))
            .guideProfilePicture(tour.getGuide().getUser().getProfilePictureUrl())
            .guideAverageRating(tour.getGuide().getAverageRating())
            .guideIsVerified(tour.getGuide().getUser().getIsVerified())
            .averageRating(stat.averageRating())
            .totalReviews(stat.totalReviews())
            .totalBookings(0L)
            .highlightsPreview(highlightsPreview)
            .build();
    }
    
    /**
     * Get all active tours from verified guides (public endpoint)
     */
    @Transactional(readOnly = true)
    public Page<TourListResponse> getVerifiedTours(Pageable pageable) {
        log.info("Fetching verified tours with pagination: page {}, size {}", 
                pageable.getPageNumber(), pageable.getPageSize());
        
        Page<Tour> verifiedTours = tourRepository.findActiveToursFromVerifiedGuidesWithImages(pageable);
        return toListPage(verifiedTours);
    }
    
    /**
     * Get all active tours from verified guides without pagination (public endpoint)
     */
    @Transactional(readOnly = true)
    public List<TourResponse> getAllVerifiedTours() {
        log.info("Fetching all verified tours");
        
        // Use a large page size to get all tours
        Pageable pageable = PageRequest.of(0, 1000, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Tour> verifiedTours = tourRepository.findActiveToursFromVerifiedGuidesWithImages(pageable);
        return verifiedTours.getContent().stream()
                .map(this::convertToTourResponse)
                .collect(Collectors.toList());
    }

    private Map<Long, TourListStats> reviewStats(List<Tour> tours) {
        List<Long> ids = tours.stream().map(Tour::getId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, TourListStats> stats = new HashMap<>();
        for (Object[] row : reviewRepository.summarizeByTourIds(ids)) {
            Long tourId = ((Number) row[0]).longValue();
            double average = row[1] == null ? 0d : ((Number) row[1]).doubleValue();
            long count = row[2] == null ? 0L : ((Number) row[2]).longValue();
            stats.put(tourId, new TourListStats(
                    BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP),
                    count));
        }
        return stats;
    }

    private Map<Long, String> primaryImageUrls(List<Tour> tours) {
        Map<Long, String> urls = new HashMap<>();
        List<Long> missing = new ArrayList<>();
        var persistence = Persistence.getPersistenceUtil();
        for (Tour tour : tours) {
            if (tour.getId() == null) {
                continue;
            }
            if (persistence.isLoaded(tour, "images") && tour.getImages() != null) {
                urls.put(tour.getId(), primaryImageUrl(tour.getImages()));
            } else {
                missing.add(tour.getId());
            }
        }
        if (missing.isEmpty()) {
            return urls;
        }
        Map<Long, String> primary = new HashMap<>();
        Map<Long, String> fallback = new HashMap<>();
        for (Object[] row : tourImageRepository.findImageRefsByTourIds(missing)) {
            Long tourId = ((Number) row[0]).longValue();
            String url = (String) row[1];
            if (Boolean.TRUE.equals(row[2])) {
                primary.putIfAbsent(tourId, url);
            } else {
                fallback.putIfAbsent(tourId, url);
            }
        }
        for (Long id : missing) {
            String url = primary.containsKey(id) ? primary.get(id) : fallback.get(id);
            if (url != null) {
                urls.put(id, url);
            }
        }
        return urls;
    }

    private String primaryImageUrl(List<TourImage> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        return images.stream()
                .filter(image -> Boolean.TRUE.equals(image.getIsPrimary()))
                .findFirst()
                .map(TourImage::getImageUrl)
                .orElse(images.get(0).getImageUrl());
    }

    private record TourListStats(BigDecimal averageRating, long totalReviews) {
        private static final TourListStats EMPTY =
                new TourListStats(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0L);
    }

}
