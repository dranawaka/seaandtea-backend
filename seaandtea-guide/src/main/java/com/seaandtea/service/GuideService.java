package com.seaandtea.service;

import com.seaandtea.dto.GuideDashboardResponse;
import com.seaandtea.dto.GuideProfileRequest;
import com.seaandtea.dto.GuideProfileResponse;
import com.seaandtea.dto.UserRoleUpdateRequest;
import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AgencyRole;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.AgencyVocabulary.DocStatus;
import com.seaandtea.entity.AgencyVocabulary.FeeSubjectType;
import com.seaandtea.entity.AgencyVocabulary.GuideLicenceCategory;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import com.seaandtea.entity.Booking;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.GuideLicence;
import com.seaandtea.entity.GuideLanguage;
import com.seaandtea.entity.GuideSpecialty;
import com.seaandtea.entity.Tour;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.AgencyMemberRepository;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.GuideLicenceRepository;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.ListingFeeRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class GuideService {
    
    private final GuideRepository guideRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final TourRepository tourRepository;
    private final BookingRepository bookingRepository;
    private final AgencyMemberRepository agencyMemberRepository;
    private final ListingFeeRepository listingFeeRepository;
    private final GuideLicenceRepository guideLicenceRepository;
    
    /**
     * Create a new guide profile for a user
     * This method assumes the user already has GUIDE role
     */
    public GuideProfileResponse createGuideProfile(Long userId, GuideProfileRequest request) {
        log.info("Creating guide profile for user ID: {} (user already has GUIDE role)", userId);
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with ID: " + userId));
        
        // Check if user already has a guide profile
        if (guideRepository.findByUserId(userId).isPresent()) {
            throw new IllegalStateException("User already has a guide profile");
        }
        
        // Create guide entity
        Guide guide = Guide.builder()
                .user(user)
                .bio(request.getBio())
                .address(blank(request.getAddress()))
                .nationalId(blank(request.getNationalId()))
                .licenceNumber(blank(request.getLicenceNumber()))
                .hourlyRate(request.getHourlyRate())
                .dailyRate(request.getDailyRate())
                .responseTimeHours(request.getResponseTimeHours())
                .isAvailable(request.getIsAvailable())
                .verificationStatus(Guide.VerificationStatus.PENDING)
                .verificationDocuments(request.getVerificationDocuments())
                .build();
        applyImageFocus(guide, request);
        
        // Save guide first to get the ID
        Guide savedGuide = guideRepository.save(guide);
        
        // Create and save specialties
        List<GuideSpecialty> specialties = request.getSpecialties().stream()
                .map(specialtyRequest -> GuideSpecialty.builder()
                        .guide(savedGuide)
                        .specialty(specialtyRequest.getSpecialty())
                        .yearsExperience(specialtyRequest.getYearsExperience())
                        .certificationUrl(specialtyRequest.getCertificationUrl())
                        .build())
                .collect(Collectors.toList());
        
        savedGuide.setSpecialties(specialties);
        
        // Create and save languages
        List<GuideLanguage> languages = request.getLanguages().stream()
                .map(languageRequest -> GuideLanguage.builder()
                        .guide(savedGuide)
                        .language(languageRequest.getLanguage())
                        .proficiencyLevel(GuideLanguage.ProficiencyLevel.valueOf(
                                languageRequest.getProficiencyLevel().toUpperCase()))
                        .build())
                .collect(Collectors.toList());
        
        savedGuide.setLanguages(languages);
        
        // Save the complete guide with relationships
        final Guide finalGuide = guideRepository.save(savedGuide);
        rememberLicence(finalGuide);
        
        log.info("Successfully created guide profile with ID: {}", finalGuide.getId());
        return mapToResponse(finalGuide);
    }
    
    /**
     * Upgrade user to GUIDE role and create their first guide profile
     * This method is for users who want to become guides
     */
    public GuideProfileResponse upgradeToGuideAndCreateProfile(Long userId, GuideProfileRequest request) {
        log.info("Upgrading user ID: {} to GUIDE role and creating profile", userId);
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with ID: " + userId));
        
        // Check if user already has a guide profile
        if (guideRepository.findByUserId(userId).isPresent()) {
            throw new IllegalStateException("User already has a guide profile");
        }
        
        // Update user role to GUIDE
        userService.updateUserRole(userId, UserRoleUpdateRequest.builder()
                .role("GUIDE")
                .build());
        
        // Create guide entity
        Guide guide = Guide.builder()
                .user(user)
                .bio(request.getBio())
                .address(blank(request.getAddress()))
                .nationalId(blank(request.getNationalId()))
                .licenceNumber(blank(request.getLicenceNumber()))
                .hourlyRate(request.getHourlyRate())
                .dailyRate(request.getDailyRate())
                .responseTimeHours(request.getResponseTimeHours())
                .isAvailable(request.getIsAvailable())
                .verificationStatus(Guide.VerificationStatus.PENDING)
                .verificationDocuments(request.getVerificationDocuments())
                .build();
        applyImageFocus(guide, request);
        
        // Save guide first to get the ID
        Guide savedGuide = guideRepository.save(guide);
        
        // Create and save specialties
        List<GuideSpecialty> specialties = request.getSpecialties().stream()
                .map(specialtyRequest -> GuideSpecialty.builder()
                        .guide(savedGuide)
                        .specialty(specialtyRequest.getSpecialty())
                        .yearsExperience(specialtyRequest.getYearsExperience())
                        .certificationUrl(specialtyRequest.getCertificationUrl())
                        .build())
                .collect(Collectors.toList());
        
        savedGuide.setSpecialties(specialties);
        
        // Create and save languages
        List<GuideLanguage> languages = request.getLanguages().stream()
                .map(languageRequest -> GuideLanguage.builder()
                        .guide(savedGuide)
                        .language(languageRequest.getLanguage())
                        .proficiencyLevel(GuideLanguage.ProficiencyLevel.valueOf(
                                languageRequest.getProficiencyLevel().toUpperCase()))
                        .build())
                .collect(Collectors.toList());
        
        savedGuide.setLanguages(languages);
        
        // Save the complete guide with relationships
        final Guide finalGuide = guideRepository.save(savedGuide);
        rememberLicence(finalGuide);
        
        log.info("Successfully upgraded user to GUIDE and created guide profile with ID: {}", finalGuide.getId());
        return mapToResponse(finalGuide);
    }
    
    /**
     * Update an existing guide profile
     */
    public GuideProfileResponse updateGuideProfile(Long guideId, GuideProfileRequest request) {
        log.info("Updating guide profile with ID: {}", guideId);
        
        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() -> new IllegalArgumentException("Guide not found with ID: " + guideId));
        
        // Update basic guide information
        guide.setBio(request.getBio());
        if (request.getAddress() != null) {
            guide.setAddress(blank(request.getAddress()));
        }
        if (request.getNationalId() != null) {
            guide.setNationalId(blank(request.getNationalId()));
        }
        if (request.getLicenceNumber() != null) {
            guide.setLicenceNumber(blank(request.getLicenceNumber()));
        }
        guide.setHourlyRate(request.getHourlyRate());
        guide.setDailyRate(request.getDailyRate());
        guide.setResponseTimeHours(request.getResponseTimeHours());
        guide.setIsAvailable(request.getIsAvailable());
        guide.setVerificationDocuments(request.getVerificationDocuments());
        applyImageFocus(guide, request);
        
        // Clear existing specialties and languages
        guide.getSpecialties().clear();
        guide.getLanguages().clear();
        
        // Add new specialties
        List<GuideSpecialty> specialties = request.getSpecialties().stream()
                .map(specialtyRequest -> GuideSpecialty.builder()
                        .guide(guide)
                        .specialty(specialtyRequest.getSpecialty())
                        .yearsExperience(specialtyRequest.getYearsExperience())
                        .certificationUrl(specialtyRequest.getCertificationUrl())
                        .build())
                .collect(Collectors.toList());
        
        guide.setSpecialties(specialties);
        
        // Add new languages
        List<GuideLanguage> languages = request.getLanguages().stream()
                .map(languageRequest -> GuideLanguage.builder()
                        .guide(guide)
                        .language(languageRequest.getLanguage())
                        .proficiencyLevel(GuideLanguage.ProficiencyLevel.valueOf(
                                languageRequest.getProficiencyLevel().toUpperCase()))
                        .build())
                .collect(Collectors.toList());
        
        guide.setLanguages(languages);
        
        // Save the updated guide
        final Guide updatedGuide = guideRepository.save(guide);
        rememberLicence(updatedGuide);
        
        log.info("Successfully updated guide profile with ID: {}", updatedGuide.getId());
        return mapToResponse(updatedGuide);
    }

    /**
     * A new photo has a different frame, so the public card goes back to the center.
     */
    public void resetImageFocus(Long guideId) {
        if (guideId == null) {
            return;
        }
        guideRepository.findById(guideId).ifPresent(guide -> {
            guide.setImageFocusX(50);
            guide.setImageFocusY(50);
            guide.setImageFocusZoom(100);
            guideRepository.save(guide);
        });
    }
    
    /**
     * Get guide profile by ID
     */
    /**
     * Public profile. Pending and rejected guides are hidden unless the caller
     * owns the profile or is an admin. Same-agency managers are allowed once
     * membership rows exist; {@link #canSeeUnverified} is the extension point.
     */
    @Transactional(readOnly = true)
    public GuideProfileResponse getGuideProfile(Long guideId, User viewer) {
        log.info("Fetching guide profile with ID: {}", guideId);

        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() -> new ResourceNotFoundException("Guide not found"));

        boolean verified = guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED;
        if (!verified && !canSeeUnverified(guide, viewer)) {
            throw new ResourceNotFoundException("Guide not found");
        }
        return toPublicResponse(guide);
    }

    protected boolean canSeeUnverified(Guide guide, User viewer) {
        if (viewer == null || guide.getUser() == null) {
            return false;
        }
        if (viewer.getRole() == User.UserRole.ADMIN) {
            return true;
        }
        if (viewer.getId() != null && viewer.getId().equals(guide.getUser().getId())) {
            return true;
        }
        if (agencyMemberRepository == null || guide.getUser().getId() == null) {
            return false;
        }
        var viewerMembership = agencyMemberRepository.findByUserIdAndStatus(viewer.getId(), MemberStatus.ACTIVE);
        var guideMembership = agencyMemberRepository.findByUserIdAndStatus(guide.getUser().getId(), MemberStatus.ACTIVE);
        if (viewerMembership.isEmpty() || guideMembership.isEmpty()) {
            return false;
        }
        boolean sameAgency = viewerMembership.get().getAgency().getId().equals(guideMembership.get().getAgency().getId());
        AgencyRole role = viewerMembership.get().getRole();
        return sameAgency && (role == AgencyRole.OWNER || role == AgencyRole.MANAGER);
    }
    
    /**
     * Full profile for an admin editor, including contact fields and verification files
     * that the public profile hides.
     */
    @Transactional(readOnly = true)
    public GuideProfileResponse getGuideProfileForManagement(Long guideId) {
        log.info("Fetching guide profile for management, ID: {}", guideId);
        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() -> new ResourceNotFoundException("Guide not found"));
        return mapToResponse(guide);
    }

    /**
     * Get guide profile by user ID
     */
    @Transactional(readOnly = true)
    public GuideProfileResponse getGuideProfileByUserId(Long userId) {
        log.info("Fetching guide profile for user ID: {}", userId);
        
        Guide guide = guideRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Guide profile not found for user ID: " + userId));
        
        return mapToResponse(guide);
    }

    /**
     * Dashboard for the signed-in user's guide profile.
     * Tour counts come from the tour table so they match My Tours.
     */
    @Transactional(readOnly = true)
    public GuideDashboardResponse getDashboard(Long userId) {
        log.info("Building guide dashboard for user ID: {}", userId);

        Guide guide = guideRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Guide profile not found"));

        List<String> warnings = new ArrayList<>();
        Integer totalTours = null;
        Integer activeTours = null;
        Integer totalBookings = null;
        Integer thisMonthBookings = null;
        BigDecimal revenue = null;
        Integer requestsToAnswer = null;
        Integer next7Days = null;
        BigDecimal recordedEarnings = null;

        try {
            List<Tour> tours = tourRepository.findAllByGuideIdOrderByCreatedAtDesc(guide.getId());
            totalTours = tours.size();
            Long active = tourRepository.countActiveByGuideId(guide.getId());
            activeTours = active == null ? 0 : active.intValue();
        } catch (RuntimeException ex) {
            log.warn("Dashboard tour counts failed for guide {}: {}", guide.getId(), ex.getMessage());
            warnings.add("Tour counts are unavailable.");
        }

        try {
            List<Booking> bookings = bookingRepository.findByGuideId(guide.getId());
            if (bookings == null) {
                bookings = List.of();
            }
            YearMonth thisMonth = YearMonth.now();
            LocalDate today = LocalDate.now();
            LocalDate week = today.plusDays(7);
            int monthCount = 0;
            int pending = 0;
            int upcoming = 0;
            int counted = 0;
            BigDecimal total = BigDecimal.ZERO;
            BigDecimal monthEarnings = BigDecimal.ZERO;
            for (Booking booking : bookings) {
                if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
                    continue;
                }
                counted++;
                if (booking.getTotalAmount() != null) {
                    total = total.add(booking.getTotalAmount());
                }
                if (booking.getStatus() == Booking.BookingStatus.PENDING) {
                    pending++;
                }
                if (booking.getBookingDate() != null
                        && !booking.getBookingDate().isBefore(today)
                        && !booking.getBookingDate().isAfter(week)) {
                    upcoming++;
                }
                if (booking.getBookingDate() != null
                        && YearMonth.from(booking.getBookingDate()).equals(thisMonth)) {
                    monthCount++;
                    if (booking.getStatus() == Booking.BookingStatus.CONFIRMED
                            || booking.getStatus() == Booking.BookingStatus.COMPLETED) {
                        if (booking.getTotalAmount() != null) {
                            monthEarnings = monthEarnings.add(booking.getTotalAmount());
                        }
                    }
                }
            }
            totalBookings = counted;
            thisMonthBookings = monthCount;
            revenue = total;
            requestsToAnswer = pending;
            next7Days = upcoming;
            recordedEarnings = monthEarnings;
        } catch (RuntimeException ex) {
            log.warn("Dashboard booking totals failed for guide {}: {}", guide.getId(), ex.getMessage());
            warnings.add("Booking totals are unavailable.");
        }

        List<String> attention = new ArrayList<>();
        if (requestsToAnswer != null && requestsToAnswer > 0) {
            attention.add(requestsToAnswer + " request" + (requestsToAnswer == 1 ? "" : "s") + " waiting");
        }

        String feeStatus = feeStatusFor(guide);
        String licenceStatus = licenceStatusFor(guide);
        var feeRecord = listingFeeRepository == null
                ? null
                : listingFeeRepository.findFirstBySubjectTypeAndSubjectIdOrderByIdDesc(FeeSubjectType.GUIDE, guide.getId());
        BigDecimal feeAmount = ONBOARDING_FEE_AMOUNT;
        String feeCurrency = ONBOARDING_FEE_CURRENCY;
        if (feeRecord != null && feeRecord.isPresent()) {
            if (feeRecord.get().getAmount() != null) {
                feeAmount = feeRecord.get().getAmount();
            }
            if (feeRecord.get().getCurrency() != null && !feeRecord.get().getCurrency().isBlank()) {
                feeCurrency = feeRecord.get().getCurrency();
            }
        }

        return GuideDashboardResponse.builder()
                .profile(mapToResponse(guide))
                .totalTours(totalTours)
                .activeTours(activeTours)
                .totalBookings(totalBookings)
                .thisMonthBookings(thisMonthBookings)
                .totalRevenue(revenue)
                .averageRating(guide.getAverageRating() != null ? guide.getAverageRating() : BigDecimal.ZERO)
                .totalReviews(guide.getTotalReviews() != null ? guide.getTotalReviews() : 0)
                .requestsToAnswer(requestsToAnswer)
                .next7DaysBookings(next7Days)
                .recordedEarningsThisMonth(recordedEarnings)
                .medianResponseHours(guide.getResponseTimeHours())
                .profileCompleteness(profileCompleteness(guide))
                .listing(GuideDashboardResponse.Listing.builder()
                        .status(guide.getVerificationStatus() == null
                                ? "PENDING" : guide.getVerificationStatus().name())
                        .feeStatus(feeStatus)
                        .feeAmount(feeAmount)
                        .feeCurrency(feeCurrency)
                        .licenceStatus(licenceStatus)
                        .build())
                .attention(attention)
                .warnings(warnings)
                .build();
    }

    private String feeStatusFor(Guide guide) {
        if (listingFeeRepository == null) {
            return guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED ? "PAID" : "DUE";
        }
        var found = listingFeeRepository.findFirstBySubjectTypeAndSubjectIdOrderByIdDesc(FeeSubjectType.GUIDE, guide.getId());
        if (found == null || found.isEmpty()) {
            return guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED ? "PAID" : "DUE";
        }
        return found.get().getStatus().name();
    }

    private String licenceStatusFor(Guide guide) {
        if (guideLicenceRepository == null) {
            return licenceNumberStatus(guide);
        }
        List<GuideLicence> licences = guideLicenceRepository.findByGuideId(guide.getId());
        if (licences == null || licences.isEmpty()) {
            return licenceNumberStatus(guide);
        }
        if (licences.stream().anyMatch(licence -> licence.getStatus() == DocStatus.VERIFIED)) {
            return "VERIFIED";
        }
        if (licences.stream().anyMatch(licence -> licence.getStatus() == DocStatus.PENDING)) {
            return "PENDING";
        }
        if (licences.stream().anyMatch(licence -> licence.getStatus() == DocStatus.EXPIRED)) {
            return "EXPIRED";
        }
        return licences.get(0).getStatus().name();
    }

    private static String licenceNumberStatus(Guide guide) {
        return guide.getLicenceNumber() != null && !guide.getLicenceNumber().isBlank() ? "ON_FILE" : "NONE";
    }

    /** A licence typed on the profile is also a licence record, so the dashboard and verification page agree. */
    private void rememberLicence(Guide guide) {
        if (guideLicenceRepository == null || guide == null || guide.getId() == null) {
            return;
        }
        String number = guide.getLicenceNumber();
        if (number == null || number.isBlank()) {
            return;
        }
        List<GuideLicence> existing = guideLicenceRepository.findByGuideId(guide.getId());
        if (existing != null && existing.stream().anyMatch(licence -> number.equals(licence.getLicenceNumber()))) {
            return;
        }
        guideLicenceRepository.save(GuideLicence.builder()
                .guide(guide)
                .category(GuideLicenceCategory.NATIONAL)
                .licenceNumber(number)
                .status(DocStatus.PENDING)
                .showNumberPublicly(false)
                .build());
    }

    static final BigDecimal ONBOARDING_FEE_AMOUNT = new BigDecimal("5000");
    static final String ONBOARDING_FEE_CURRENCY = "LKR";

    private int profileCompleteness(Guide guide) {
        int filled = 0;
        int total = 6;
        if (guide.getBio() != null && !guide.getBio().isBlank()) filled++;
        if (guide.getUser() != null && guide.getUser().getProfilePictureUrl() != null) filled++;
        if (guide.getPublicPhone() != null && !guide.getPublicPhone().isBlank()) filled++;
        if (guide.getHourlyRate() != null || guide.getDailyRate() != null) filled++;
        if (guide.getLanguages() != null && !guide.getLanguages().isEmpty()) filled++;
        if (guide.getSpecialties() != null && !guide.getSpecialties().isEmpty()) filled++;
        return (filled * 100) / total;
    }
    
    /**
     * Check if user has a guide profile
     */
    @Transactional(readOnly = true)
    public boolean hasGuideProfile(Long userId) {
        return guideRepository.findByUserId(userId).isPresent();
    }
    
    /**
     * Delete guide profile
     */
    public void deleteGuideProfile(Long guideId) {
        log.info("Deleting guide profile with ID: {}", guideId);
        
        if (!guideRepository.existsById(guideId)) {
            throw new IllegalArgumentException("Guide not found with ID: " + guideId);
        }
        
        guideRepository.deleteById(guideId);
        log.info("Successfully deleted guide profile with ID: {}", guideId);
    }
    
    /**
     * Get guides by verification status
     */
    @Transactional(readOnly = true)
    public List<GuideProfileResponse> getGuidesByVerificationStatus(Guide.VerificationStatus status) {
        log.info("Fetching guides with verification status: {}", status);
        
        List<Guide> guides = guideRepository.findByVerificationStatus(status);
        return guides.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Get guides by verification status with pagination
     */
    @Transactional(readOnly = true)
    public Page<GuideProfileResponse> getGuidesByVerificationStatusPaginated(
            Guide.VerificationStatus status, Pageable pageable) {
        log.info("Fetching guides with verification status: {} (page: {}, size: {})", 
                status, pageable.getPageNumber(), pageable.getPageSize());
        
        Page<Guide> guides = guideRepository.findByVerificationStatus(status, pageable);
        return guides.map(this::mapToResponse);
    }
    
    /**
     * Get all guides
     */
    @Transactional(readOnly = true)
    public List<GuideProfileResponse> getAllGuides() {
        log.info("Fetching all guides");
        
        List<Guide> guides = guideRepository.findAll();
        return guides.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Get all verified guides (public endpoint)
     */
    @Transactional(readOnly = true)
    public List<GuideProfileResponse> getAllVerifiedGuides() {
        log.info("Fetching all verified guides for public endpoint");
        
        List<Guide> verifiedGuides = guideRepository.findByVerificationStatus(Guide.VerificationStatus.VERIFIED);
        return verifiedGuides.stream()
                .map(this::toPublicResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Get verified guides with pagination (public endpoint)
     */
    @Transactional(readOnly = true)
    public Page<GuideProfileResponse> getVerifiedGuidesPaginated(Pageable pageable) {
        log.info("Fetching verified guides with pagination: page {}, size {}", 
                pageable.getPageNumber(), pageable.getPageSize());
        
        Page<Guide> verifiedGuides = guideRepository.findByVerificationStatus(Guide.VerificationStatus.VERIFIED, pageable);
        return verifiedGuides.map(this::toPublicResponse);
    }
    
    /**
     * Verify guide profile (approve)
     */
    public GuideProfileResponse verifyGuideProfile(Long guideId) {
        log.info("Verifying guide profile with ID: {}", guideId);
        
        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() -> new IllegalArgumentException("Guide not found with ID: " + guideId));
        
        if (guide.getVerificationStatus() == Guide.VerificationStatus.VERIFIED) {
            throw new IllegalStateException("Guide is already verified");
        }
        
        guide.setVerificationStatus(Guide.VerificationStatus.VERIFIED);
        Guide updatedGuide = guideRepository.save(guide);
        
        log.info("Successfully verified guide profile with ID: {}", guideId);
        return mapToResponse(updatedGuide);
    }
    
    /**
     * Reject guide profile
     */
    public GuideProfileResponse rejectGuideProfile(Long guideId, String reason) {
        log.info("Rejecting guide profile with ID: {} for reason: {}", guideId, reason);
        
        Guide guide = guideRepository.findById(guideId)
                .orElseThrow(() -> new IllegalArgumentException("Guide not found with ID: " + guideId));
        
        if (guide.getVerificationStatus() == Guide.VerificationStatus.REJECTED) {
            throw new IllegalStateException("Guide is already rejected");
        }
        
        guide.setVerificationStatus(Guide.VerificationStatus.REJECTED);
        // You could add a rejection reason field to the Guide entity if needed
        Guide updatedGuide = guideRepository.save(guide);
        
        log.info("Successfully rejected guide profile with ID: {}", guideId);
        return mapToResponse(updatedGuide);
    }
    
    /**
     * Public guide payloads omit the account email, public phone, public e-mail, and verification files.
     * The guide's own website can stay on the public profile.
     */
    private GuideProfileResponse toPublicResponse(Guide guide) {
        GuideProfileResponse response = mapToResponse(guide);
        response.setUserEmail(null);
        response.setPublicEmail(null);
        response.setPublicPhone(null);
        response.setPublicPhoneSecondary(null);
        response.setVerificationDocuments(null);
        if (response.getSpecialties() != null) {
            response.getSpecialties().forEach(specialty -> specialty.setCertificationUrl(null));
        }
        if (agencyMemberRepository != null && guide.getUser() != null) {
            agencyMemberRepository.findByUserIdAndStatus(guide.getUser().getId(), MemberStatus.ACTIVE)
                    .filter(member -> member.getAgency() != null && member.getAgency().getStatus() == AgencyStatus.VERIFIED)
                    .ifPresent(member -> response.setAgencyName(member.getAgency().getName()));
        }
        if (guideLicenceRepository != null && guide.getId() != null) {
            guideLicenceRepository.findByGuideId(guide.getId()).stream()
                    .filter(licence -> Boolean.TRUE.equals(licence.getShowNumberPublicly()))
                    .filter(licence -> licence.getStatus() == DocStatus.VERIFIED)
                    .findFirst()
                    .ifPresent(licence -> response.setPublicLicenceLabel(licence.getCategory().name() + " " + licence.getLicenceNumber()));
        }
        return response;
    }

    /**
     * Map Guide entity to GuideProfileResponse DTO.
     * Includes email and verification files for the owner and admins.
     */
    private GuideProfileResponse mapToResponse(Guide guide) {
        return GuideProfileResponse.builder()
                .id(guide.getId())
                .userId(guide.getUser().getId())
                .userFirstName(guide.getUser().getFirstName())
                .userLastName(guide.getUser().getLastName())
                .userEmail(guide.getUser().getEmail())
                .profilePictureUrl(guide.getUser().getProfilePictureUrl())
                .imageFocusX(guide.getImageFocusX() == null ? 50 : guide.getImageFocusX())
                .imageFocusY(guide.getImageFocusY() == null ? 50 : guide.getImageFocusY())
                .imageFocusZoom(guide.getImageFocusZoom() == null ? 100 : guide.getImageFocusZoom())
                .bio(guide.getBio())
                .address(guide.getAddress())
                .nationalId(guide.getNationalId())
                .licenceNumber(guide.getLicenceNumber())
                .companyName(guide.getCompanyName())
                .publicEmail(guide.getPublicEmail())
                .publicPhone(guide.getPublicPhone())
                .publicPhoneSecondary(guide.getPublicPhoneSecondary())
                .website(guide.getWebsite())
                .hourlyRate(guide.getHourlyRate())
                .dailyRate(guide.getDailyRate())
                .responseTimeHours(guide.getResponseTimeHours())
                .isAvailable(guide.getIsAvailable())
                .totalTours(guide.getTotalTours() != null ? guide.getTotalTours() : 0)
                .averageRating(guide.getAverageRating())
                .totalReviews(guide.getTotalReviews() != null ? guide.getTotalReviews() : 0)
                .verificationStatus(guide.getVerificationStatus() != null
                        ? guide.getVerificationStatus().name()
                        : Guide.VerificationStatus.PENDING.name())
                .verificationDocuments(guide.getVerificationDocuments())
                .createdAt(guide.getCreatedAt())
                .updatedAt(guide.getUpdatedAt())
                .specialties(safeList(guide.getSpecialties()).stream()
                        .map(this::mapSpecialtyToResponse)
                        .collect(Collectors.toList()))
                .languages(safeList(guide.getLanguages()).stream()
                        .map(this::mapLanguageToResponse)
                        .collect(Collectors.toList()))
                .build();
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? List.of() : values;
    }

    private void applyImageFocus(Guide guide, GuideProfileRequest request) {
        guide.setImageFocusX(imageFocus(request.getImageFocusX(), guide.getImageFocusX()));
        guide.setImageFocusY(imageFocus(request.getImageFocusY(), guide.getImageFocusY()));
        guide.setImageFocusZoom(imageZoom(request.getImageFocusZoom(), guide.getImageFocusZoom()));
    }

    private static Integer imageFocus(Integer value, Integer current) {
        if (value == null) {
            return current == null ? 50 : current;
        }
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException("Image position must be between 0 and 100");
        }
        return value;
    }

    private static Integer imageZoom(Integer value, Integer current) {
        if (value == null) {
            return current == null ? 100 : current;
        }
        if (value < 100 || value > 200) {
            throw new IllegalArgumentException("Image zoom must be between 100 and 200");
        }
        int snapped = Math.round(value / 5.0f) * 5;
        return Math.min(200, Math.max(100, snapped));
    }

    private static String blank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
    
    private GuideProfileResponse.GuideSpecialtyResponse mapSpecialtyToResponse(GuideSpecialty specialty) {
        return GuideProfileResponse.GuideSpecialtyResponse.builder()
                .id(specialty.getId())
                .specialty(specialty.getSpecialty())
                .yearsExperience(specialty.getYearsExperience())
                .certificationUrl(specialty.getCertificationUrl())
                .createdAt(specialty.getCreatedAt())
                .build();
    }
    
    private GuideProfileResponse.GuideLanguageResponse mapLanguageToResponse(GuideLanguage language) {
        return GuideProfileResponse.GuideLanguageResponse.builder()
                .id(language.getId())
                .language(language.getLanguage())
                .proficiencyLevel(language.getProficiencyLevel() != null
                        ? language.getProficiencyLevel().name()
                        : null)
                .createdAt(language.getCreatedAt())
                .build();
    }
}
