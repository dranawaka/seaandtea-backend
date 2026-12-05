package com.seaandtea.guide;

import com.seaandtea.entity.Guide;
import com.seaandtea.entity.User;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.seaandtea.service.FileUploadService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GuideHardeningApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private GuideRepository guides;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private FileUploadService fileUploadService;

    private String ownerToken;
    private String otherToken;
    private String adminToken;
    private Long pendingGuideId;

    @BeforeEach
    void fixtures() {
        User owner = user("pending-guide@example.test", User.UserRole.GUIDE);
        User other = user("other-guide@example.test", User.UserRole.GUIDE);
        User admin = user("guide-admin@example.test", User.UserRole.ADMIN);
        ownerToken = jwtService.generateTokenWithUserId(owner, owner.getId());
        otherToken = jwtService.generateTokenWithUserId(other, other.getId());
        adminToken = jwtService.generateTokenWithUserId(admin, admin.getId());
        pendingGuideId = guides.findByUserId(owner.getId()).orElseGet(() -> guides.save(Guide.builder()
                .user(owner)
                .bio("Pending guide used only in tests.")
                .verificationStatus(Guide.VerificationStatus.PENDING)
                .build())).getId();
    }

    @Test
    void pendingGuideIsHiddenUnlessOwnerOrAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/guides/" + pendingGuideId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/guides/" + pendingGuideId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/guides/" + pendingGuideId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pendingGuideId))
                .andExpect(jsonPath("$.userEmail").doesNotExist());
        mockMvc.perform(get("/api/v1/guides/" + pendingGuideId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void guideDashboardSurvivesMissingBookings() throws Exception {
        mockMvc.perform(get("/api/v1/guides/dashboard")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTours").value(0))
                .andExpect(jsonPath("$.totalRevenue").value(0))
                .andExpect(jsonPath("$.profile.id").value(pendingGuideId));
    }

    @Test
    void guideCartIsEmptyInsteadOfFailing() throws Exception {
        mockMvc.perform(get("/api/v1/cart")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    private User user(String email, User.UserRole role) {
        return users.findByEmail(email).orElseGet(() -> {
            User created = new User();
            created.setEmail(email);
            created.setPassword("test");
            created.setFirstName("Nimal");
            created.setLastName("Perera");
            created.setRole(role);
            created.setIsActive(true);
            created.setIsVerified(true);
            created.setAuthProvider("LOCAL");
            return users.save(created);
        });
    }
}
