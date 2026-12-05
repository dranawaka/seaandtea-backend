package com.seaandtea.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.GuideLanguage;
import com.seaandtea.entity.GuideSpecialty;
import com.seaandtea.entity.Tour;
import com.seaandtea.entity.TourImage;
import com.seaandtea.entity.TourItineraryDay;
import com.seaandtea.entity.User;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(prefix = "catalog.ceylon-my-dream", name = "seed", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class CeylonMyDreamSeeder implements ApplicationRunner {

    static final List<String> SEEDS = List.of(
            "seed/ceylon-my-dream.json",
            "seed/pearl-paradise.json");

    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final GuideRepository guideRepository;
    private final TourRepository tourRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        for (String seed : SEEDS) {
            JsonNode root = objectMapper.readTree(new ClassPathResource(seed).getInputStream());
            seedCatalog(root);
        }
    }

    private void seedCatalog(JsonNode root) {
        JsonNode guideNode = root.path("guide");
        String email = guideNode.path("email").asText("").trim();
        if (email.isEmpty()) {
            return;
        }
        String company = guideNode.path("companyName").asText("guide catalog");
        int expectedTours = root.withArray("tours").size();
        var existingUser = userRepository.findByEmailIgnoreCase(email);
        if (existingUser.isPresent()) {
            var existingGuide = guideRepository.findByUserId(existingUser.get().getId());
            long existingTours = existingGuide.map(guide -> tourRepository.countActiveByGuideId(guide.getId())).orElse(0L);
            if (existingGuide.isPresent() && (existingTours > 0 || expectedTours == 0)) {
                log.info("{} catalog already present", company);
                return;
            }
            if (existingGuide.isPresent()) {
                Guide guide = existingGuide.get();
                int saved = saveTours(guide, root);
                guide.setTotalTours(saved);
                guideRepository.save(guide);
                log.info("Added {} with {} tour packages", company, saved);
                return;
            }
        }

        User user = existingUser.orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                .firstName(guideNode.path("firstName").asText("Guide"))
                .lastName(guideNode.path("lastName").asText("Operator"))
                .phone(text(guideNode, "phone"))
                .nationality("Sri Lankan")
                .profilePictureUrl(text(guideNode, "profilePictureUrl"))
                .authProvider("LOCAL")
                .isVerified(true)
                .isActive(true)
                .role(User.UserRole.GUIDE)
                .build()));
        String picture = text(guideNode, "profilePictureUrl");
        if (picture != null && (user.getProfilePictureUrl() == null || user.getProfilePictureUrl().isBlank())) {
            user.setProfilePictureUrl(picture);
            userRepository.save(user);
        }

        Guide guide = guideRepository.findByUserId(user.getId()).orElseGet(() -> Guide.builder()
                .user(user)
                .bio(guideNode.path("bio").asText())
                .companyName(text(guideNode, "companyName"))
                .publicEmail(text(guideNode, "publicEmail"))
                .publicPhone(text(guideNode, "publicPhone"))
                .publicPhoneSecondary(text(guideNode, "publicPhoneSecondary"))
                .address(text(guideNode, "address"))
                .website(text(guideNode, "website"))
                .responseTimeHours(24)
                .isAvailable(true)
                .totalTours(root.withArray("tours").size())
                .averageRating(BigDecimal.ZERO)
                .totalReviews(0)
                .verificationStatus(Guide.VerificationStatus.VERIFIED)
                .build());

        List<GuideSpecialty> specialties = new ArrayList<>();
        for (JsonNode specialty : guideNode.withArray("specialties")) {
            specialties.add(GuideSpecialty.builder()
                    .guide(guide)
                    .specialty(specialty.asText())
                    .build());
        }
        guide.setSpecialties(specialties);

        List<GuideLanguage> languages = new ArrayList<>();
        for (JsonNode language : guideNode.withArray("languages")) {
            languages.add(GuideLanguage.builder()
                    .guide(guide)
                    .language(language.path("language").asText("English"))
                    .proficiencyLevel(GuideLanguage.ProficiencyLevel.valueOf(
                            language.path("proficiency").asText("FLUENT")))
                    .build());
        }
        guide.setLanguages(languages);
        guide.setTotalTours(root.withArray("tours").size());
        guideRepository.save(guide);

        int saved = saveTours(guide, root);
        log.info("Added {} with {} tour packages", company, saved);
    }

    private int saveTours(Guide guide, JsonNode root) {
        int saved = 0;
        for (JsonNode tourNode : root.withArray("tours")) {
            String title = tourNode.path("title").asText();
            Tour tour = Tour.builder()
                    .guide(guide)
                    .title(title)
                    .description(tourNode.path("description").asText())
                    .category(Tour.TourCategory.valueOf(tourNode.path("category").asText()))
                    .destination(tourNode.path("destination").asText("Sri Lanka"))
                    .durationHours(tourNode.path("durationHours").asInt(24))
                    .pricePerPerson(null)
                    .instantBooking(false)
                    .securePayment(true)
                    .languages(List.of("English"))
                    .itinerary(days(tourNode))
                    .departureTime(LocalTime.of(8, 0))
                    .meetingPoint(text(tourNode, "meetingPoint"))
                    .cancellationPolicy(text(tourNode, "cancellationPolicy"))
                    .isActive(true)
                    .build();
            TourImage image = TourImage.builder()
                    .tour(tour)
                    .imageUrl(tourNode.path("imageUrl").asText())
                    .isPrimary(true)
                    .altText(tourNode.path("imageAlt").asText(title))
                    .build();
            tour.setImages(List.of(image));
            tourRepository.save(tour);
            saved++;
        }
        return saved;
    }

    private List<TourItineraryDay> days(JsonNode tourNode) {
        List<TourItineraryDay> days = new ArrayList<>();
        for (JsonNode day : tourNode.withArray("itinerary")) {
            List<String> places = new ArrayList<>();
            for (JsonNode place : day.withArray("places")) {
                if (!place.asText("").isBlank()) {
                    places.add(place.asText());
                }
            }
            days.add(new TourItineraryDay(
                    day.path("day").asInt(days.size() + 1),
                    text(day, "title"),
                    text(day, "description"),
                    text(day, "notes"),
                    places));
        }
        return days;
    }

    private String text(JsonNode node, String field) {
        String value = node.path(field).asText("");
        return value.isBlank() ? null : value;
    }
}
