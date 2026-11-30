package com.seaandtea.actuator;

import com.seaandtea.entity.User;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActuatorHealthDisclosureTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private JwtService jwtService;

    private String adminToken;
    private String userToken;

    @BeforeEach
    void tokens() {
        adminToken = token("actuator-admin@example.com", User.UserRole.ADMIN);
        userToken = token("actuator-user@example.com", User.UserRole.USER);
    }

    @Test
    void publicHealthIsStatusOnly() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(content().string(not(containsString("diskSpace"))))
                .andExpect(content().string(not(containsString("database"))));
    }

    @Test
    void publicComponentPathsAreHidden() throws Exception {
        mockMvc.perform(get("/actuator/health/db")).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/health/diskSpace")).andExpect(status().isNotFound());
    }

    @Test
    void signedInUserDoesNotSeeComponentDetails() throws Exception {
        mockMvc.perform(get("/actuator/health").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void adminSeesDatabaseAndDiskComponents() throws Exception {
        mockMvc.perform(get("/actuator/health").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.diskSpace.status").value("UP"));
    }

    private String token(String email, User.UserRole role) {
        User user = users.findByEmail(email).orElseGet(() -> {
            User created = new User();
            created.setEmail(email);
            created.setPassword("test");
            created.setFirstName("Health");
            created.setLastName("Check");
            created.setRole(role);
            created.setIsActive(true);
            created.setIsVerified(true);
            created.setAuthProvider("LOCAL");
            return users.save(created);
        });
        return jwtService.generateTokenWithUserId(user, user.getId());
    }
}
