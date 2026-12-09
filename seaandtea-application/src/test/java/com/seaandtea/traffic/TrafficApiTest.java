package com.seaandtea.traffic;

import com.seaandtea.entity.Guide;
import com.seaandtea.entity.NewsPost;
import com.seaandtea.entity.Tour;
import com.seaandtea.entity.User;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.NewsPostRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.schema.PendingColumnPatch;
import com.seaandtea.security.JwtService;
import com.seaandtea.service.FileUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrafficApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private GuideRepository guides;

    @Autowired
    private TourRepository tours;

    @Autowired
    private NewsPostRepository articles;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PendingColumnPatch columnPatch;

    @MockBean
    private FileUploadService fileUploadService;

    private String adminToken;
    private String userToken;
    private Long tourId;
    private Long guideId;
    private Long articleId;

    @BeforeEach
    void fixtures() {
        User admin = user("traffic-admin@example.test", User.UserRole.ADMIN);
        User traveler = user("traffic-user@example.test", User.UserRole.USER);
        User guideUser = user("traffic-guide@example.test", User.UserRole.GUIDE);
        adminToken = jwtService.generateTokenWithUserId(admin, admin.getId());
        userToken = jwtService.generateTokenWithUserId(traveler, traveler.getId());
        Guide guide = guides.findByUserId(guideUser.getId()).orElseGet(() -> guides.save(Guide.builder()
                .user(guideUser)
                .bio("Traffic test guide")
                .verificationStatus(Guide.VerificationStatus.VERIFIED)
                .build()));
        guideId = guide.getId();
        tourId = tours.save(Tour.builder()
                .guide(guide)
                .title("Tea trail " + UUID.randomUUID())
                .category(Tour.TourCategory.TEA_TOURS)
                .durationHours(4)
                .build()).getId();
        articleId = articles.save(NewsPost.builder()
                .title("Home tea " + UUID.randomUUID())
                .body("A short story from the hills.")
                .author(admin)
                .isPublished(true)
                .build()).getId();
    }

    @Test
    void viewAndPresenceShowUpForAdminOnly() throws Exception {
        String visitor = UUID.randomUUID().toString();
        String title = tours.findById(tourId).orElseThrow().getTitle();

        mockMvc.perform(post("/api/v1/traffic/view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-vercel-ip-country", "lk")
                        .content("{\"visitorKey\":\"" + visitor + "\",\"pageType\":\"TOUR\",\"pageId\":" + tourId + "}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/traffic/view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-vercel-ip-country", "LK")
                        .content("{\"visitorKey\":\"" + visitor + "\",\"pageType\":\"TOUR\",\"pageId\":" + tourId + "}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/traffic/presence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-vercel-ip-country", "LK")
                        .header("x-vercel-ip-city", "Colombo%20Fort")
                        .header("x-vercel-forwarded-for", "203.0.113.10")
                        .header("x-forwarded-for", "198.51.100.20, 10.0.0.1")
                        .content("{\"visitorKey\":\"" + visitor + "\",\"path\":\"/tour/" + tourId + "\",\"pageType\":\"TOUR\",\"pageId\":" + tourId + "}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/admin/traffic/pages").param("range", "7d")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/traffic/live")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/traffic/pages").param("range", "7d")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tourViews").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.tourSeries.length()").value(7))
                .andExpect(jsonPath("$.previousTourViews").isNumber())
                .andExpect(jsonPath("$.tours[?(@.pageId == " + tourId + ")].title").value(org.hamcrest.Matchers.hasItem(title)))
                .andExpect(jsonPath("$.tours[?(@.pageId == " + tourId + ")].countries[0].country").value(org.hamcrest.Matchers.hasItem("LK")));

        mockMvc.perform(get("/api/v1/admin/traffic/live")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeVisitors").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.visitors[?(@.pageId == " + tourId + ")].country").value(org.hamcrest.Matchers.hasItem("LK")))
                .andExpect(jsonPath("$.visitors[?(@.pageId == " + tourId + ")].city").value(org.hamcrest.Matchers.hasItem("Colombo Fort")))
                .andExpect(jsonPath("$.visitors[?(@.pageId == " + tourId + ")].ip").value(org.hamcrest.Matchers.hasItem("203.0.113.10")))
                .andExpect(jsonPath("$.ips[?(@.ip == '203.0.113.10')].country").value(org.hamcrest.Matchers.hasItem("LK")))
                .andExpect(jsonPath("$.visitors[?(@.pageId == " + tourId + ")].title").value(org.hamcrest.Matchers.hasItem(title)));

        String articleTitle = articles.findById(articleId).orElseThrow().getTitle();
        mockMvc.perform(post("/api/v1/traffic/view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-vercel-ip-country", "GB")
                        .content("{\"visitorKey\":\"" + visitor + "\",\"pageType\":\"HOME\",\"pageId\":1}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/traffic/view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-vercel-ip-country", "GB")
                        .content("{\"visitorKey\":\"" + visitor + "\",\"pageType\":\"ARTICLE\",\"pageId\":" + articleId + "}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/admin/traffic/pages").param("range", "7d")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeViews").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.articleViews").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.articles[?(@.pageId == " + articleId + ")].title").value(org.hamcrest.Matchers.hasItem(articleTitle)));

        mockMvc.perform(get("/api/v1/news/" + articleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/api/v1/traffic/view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visitorKey\":\"not-a-uuid\",\"pageType\":\"GUIDE\",\"pageId\":" + guideId + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/traffic/presence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visitorKey\":\"" + visitor + "\",\"path\":\"/admin/traffic\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void presenceWorksAfterTheIpColumnIsAdded() throws Exception {
        jdbc.execute("ALTER TABLE traffic_presence DROP COLUMN IF EXISTS ip_address");
        try {
            columnPatch.run(null);
            String visitor = UUID.randomUUID().toString();
            mockMvc.perform(post("/api/v1/traffic/presence")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"visitorKey\":\"" + visitor + "\",\"path\":\"/guides\"}"))
                    .andExpect(status().isNoContent());
        } finally {
            columnPatch.run(null);
        }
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
