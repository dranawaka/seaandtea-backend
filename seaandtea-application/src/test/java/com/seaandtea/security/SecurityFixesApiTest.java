package com.seaandtea.security;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.agency.AgencyDeskService;
import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AgencyRole;
import com.seaandtea.entity.AgencyVocabulary.MemberKind;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.Tour;
import com.seaandtea.entity.User;
import com.seaandtea.oauth.OAuthIdentity;
import com.seaandtea.oauth.OAuthReturnTargets;
import com.seaandtea.repository.AgencyMemberRepository;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "cloudinary.folder=sea-and-tea")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityFixesApiTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private UserRepository users;
    @Autowired private GuideRepository guides;
    @Autowired private TourRepository tours;
    @Autowired private AgencyMemberRepository members;
    @Autowired private AgencyDeskService agencies;
    @Autowired private AuthService auth;
    @Autowired private JwtService jwt;
    @Autowired private PasswordEncoder encoder;
    @MockBean private Cloudinary cloudinary;

    private Uploader uploader;

    @BeforeEach
    void storage() throws Exception {
        uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.destroy(any(), any())).thenReturn(Map.of("result", "ok"));
    }

    // Social sign-in return address

    @ParameterizedTest
    @ValueSource(strings = {"https://attacker.vercel.app", "https://attacker.onrender.com", "https://evil.example"})
    void signInNeverReturnsToASiteSomeoneElseCanPublish(String origin) throws Exception {
        mockMvc.perform(get("/api/v1/auth/oauth/google").param("returnTo", origin))
                .andExpect(redirectedUrlPattern("http://localhost:3000/auth/callback#*"));
    }

    @Test
    void signInStillReturnsToTheRealSite() throws Exception {
        mockMvc.perform(get("/api/v1/auth/oauth/google").param("returnTo", "https://www.seaandtea.com"))
                .andExpect(redirectedUrlPattern("https://www.seaandtea.com/auth/callback#*"));
    }

    @Test
    void signInFallsBackToTheConfiguredFrontend() {
        assertEquals("https://seaandtea.vercel.app",
                new OAuthReturnTargets("https://seaandtea.vercel.app/").configuredOrigin());
    }

    @Test
    void previewSitesCanStillCallTheApi() throws Exception {
        mockMvc.perform(options("/api/v1/tours")
                        .header("Origin", "https://preview.vercel.app")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://preview.vercel.app"));
    }

    // Signing key

    @ParameterizedTest
    @ValueSource(strings = {"", "not-base64-at-all", "c2hvcnQ="})
    void refusesToStartWithoutAUsableSigningKey(String secret) {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secret);
        assertThrows(IllegalStateException.class, service::checkSigningKey);
    }

    // Agency ownership

    @Test
    void ownershipCannotBeTransferredToAMemberOfAnotherAgency() throws Exception {
        Agency victim = agency(user(User.UserRole.GUIDE));
        AgencyMember accomplice = member(victim, AgencyRole.GUIDE);
        User attacker = user(User.UserRole.GUIDE);
        Agency own = agency(attacker);

        transfer(attacker, own, accomplice, 404);

        assertEquals(AgencyRole.GUIDE, members.findById(accomplice.getId()).orElseThrow().getRole());
        assertEquals(AgencyRole.OWNER, roleOf(attacker));
    }

    @Test
    void ownershipCannotBeTransferredToAFormerMember() throws Exception {
        User owner = user(User.UserRole.GUIDE);
        Agency agency = agency(owner);
        AgencyMember former = member(agency, AgencyRole.GUIDE);
        former.setStatus(MemberStatus.LEFT);
        former.refreshActiveKey();
        members.saveAndFlush(former);

        transfer(owner, agency, former, 404);

        assertEquals(AgencyRole.OWNER, roleOf(owner));
    }

    @Test
    void ownershipCanBeTransferredInsideTheAgency() throws Exception {
        User owner = user(User.UserRole.GUIDE);
        Agency agency = agency(owner);
        AgencyMember next = member(agency, AgencyRole.GUIDE);

        transfer(owner, agency, next, 204);

        assertEquals(AgencyRole.OWNER, roleOf(next.getUser()));
        assertEquals(AgencyRole.MANAGER, roleOf(owner));
    }

    @Test
    void managersCanInviteStaffButNotOwners() throws Exception {
        Agency agency = agency(user(User.UserRole.GUIDE));
        User manager = member(agency, AgencyRole.MANAGER).getUser();

        invite(manager, agency, "OWNER", 403);
        invite(manager, agency, "GUIDE", 200);
        invite(manager, agency, "MANAGER", 200);
    }

    @Test
    void adminsCanStillInviteAnOwner() throws Exception {
        mockMvc.perform(post("/api/v1/admin/agencies/invites")
                        .header("Authorization", bearer(user(User.UserRole.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"operator@example.com\",\"name\":\"New Operator\"}"))
                .andExpect(status().isOk());
    }

    // Accounts registered with someone else's email

    @Test
    void confirmingTheEmailLocksOutWhoeverRegisteredItFirst() throws Exception {
        String email = email();
        String registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD,
                                "firstName", "Not", "lastName", "Owner"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String earlyToken = json.readTree(registered).path("accessToken").asText();
        myTrips(earlyToken, 200);

        String ownerToken = auth.loginWithOAuth(google(email)).getAccessToken();

        login(email, 401);
        myTrips(earlyToken, 403);
        myTrips(ownerToken, 200);
    }

    @Test
    void verifiedAccountsKeepTheirPasswordWhenLinked() throws Exception {
        User verified = user(User.UserRole.USER);
        auth.loginWithOAuth(google(verified.getEmail()));
        login(verified.getEmail(), 200);
    }

    // Image deletion

    @Test
    void guidesCanOnlyDeleteImagesFromTheirOwnTours() throws Exception {
        User owner = user(User.UserRole.GUIDE);
        User other = user(User.UserRole.GUIDE);
        String path = "sea-and-tea/tours/" + tour(owner).getId() + "/images/tour_1";
        String url = "https://res.cloudinary.com/demo/image/upload/v1/" + path + ".webp";

        deleteImage(other, url, 403);
        verify(uploader, never()).destroy(any(), any());

        deleteImage(owner, url, 200);
        verify(uploader).destroy(eq(path), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"profiles/profile_1", "homepage/slider/slider_1", "products/1/images/product_1",
            "private/licence/1/private_1", "tours/999999999/images/tour_1"})
    void guidesCannotDeleteOtherSiteImagesButAdminsCan(String path) throws Exception {
        String url = "https://res.cloudinary.com/demo/image/upload/v1/sea-and-tea/" + path + ".webp";
        deleteImage(user(User.UserRole.GUIDE), url, 403);
        verify(uploader, never()).destroy(any(), any());
        deleteImage(user(User.UserRole.ADMIN), url, 200);
    }

    private void transfer(User actor, Agency agency, AgencyMember to, int expected) throws Exception {
        mockMvc.perform(post("/api/v1/agencies/{id}/transfer-ownership", agency.getId())
                        .header("Authorization", bearer(actor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toMemberId\":" + to.getId() + "}"))
                .andExpect(status().is(expected));
    }

    private void invite(User actor, Agency agency, String role, int expected) throws Exception {
        mockMvc.perform(post("/api/v1/agencies/{id}/invites", agency.getId())
                        .header("Authorization", bearer(actor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email(), "role", role))))
                .andExpect(status().is(expected));
    }

    private void login(String email, int expected) throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().is(expected));
    }

    private void myTrips(String token, int expected) throws Exception {
        mockMvc.perform(get("/api/v1/bookings").header("Authorization", "Bearer " + token))
                .andExpect(status().is(expected));
    }

    private void deleteImage(User actor, String url, int expected) throws Exception {
        mockMvc.perform(delete("/api/v1/upload/image").param("imageUrl", url)
                        .header("Authorization", bearer(actor)))
                .andExpect(status().is(expected));
    }

    private OAuthIdentity google(String email) {
        return OAuthIdentity.from("google", Map.of(
                "sub", UUID.randomUUID().toString(), "email", email, "email_verified", true, "given_name", "Real"));
    }

    private Agency agency(User owner) {
        return agencies.create(owner, "Agency", "agency-" + UUID.randomUUID().toString().substring(0, 8), null);
    }

    private AgencyMember member(Agency agency, AgencyRole role) {
        AgencyMember member = AgencyMember.builder().agency(agency).user(user(User.UserRole.GUIDE)).role(role)
                .kind(MemberKind.MEMBER).status(MemberStatus.ACTIVE).showOnPublicPage(true).build();
        member.refreshActiveKey();
        return members.saveAndFlush(member);
    }

    private AgencyRole roleOf(User user) {
        return members.findByUserIdAndStatus(user.getId(), MemberStatus.ACTIVE).orElseThrow().getRole();
    }

    private Tour tour(User owner) {
        Guide guide = guides.save(Guide.builder().user(owner).bio("Guide").hourlyRate(BigDecimal.TEN).isAvailable(true)
                .verificationStatus(Guide.VerificationStatus.VERIFIED).build());
        return tours.save(Tour.builder().guide(guide).title("Walk").description("Walk")
                .category(Tour.TourCategory.CULTURAL_TOURS).destination("Ella").durationHours(4).maxGroupSize(5)
                .pricePerPerson(BigDecimal.TEN).isActive(true).build());
    }

    private User user(User.UserRole role) {
        return users.save(User.builder().email(email()).password(encoder.encode(PASSWORD)).firstName("Test")
                .lastName("User").role(role).isActive(true).isVerified(true).authProvider("LOCAL").build());
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }

    private String bearer(User user) {
        return "Bearer " + jwt.generateTokenWithUserId(user, user.getId());
    }
}
