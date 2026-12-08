package com.seaandtea.thingstodo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.User;
import com.seaandtea.repository.EventRepository;
import com.seaandtea.security.JwtService;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.service.EventsSeedImporter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "things-to-do.seed.enabled=true")
class EventsExperienceApiTest {

    private static final Set<String> FORBIDDEN = Set.of("email", "phone", "password", "whatsapp", "reservationsEmail");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventsSeedImporter importer;

    @Autowired
    private EventRepository events;

    @Autowired
    private UserRepository users;

    @Autowired
    private JwtService jwtService;

    @Test
    void publicEventsHideDraftsAndContactFields() throws Exception {
        mockMvc.perform(get("/api/v1/events/does-not-exist")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/events/duruthu-perahera-kelaniya")).andExpect(status().isNotFound());
        String list = mockMvc.perform(get("/api/v1/events").param("size", "50"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoContact(objectMapper.readTree(list));
        String detail = mockMvc.perform(get("/api/v1/events/vesak"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("vesak"))
                .andReturn().getResponse().getContentAsString();
        assertNoContact(objectMapper.readTree(detail));
        String tours = mockMvc.perform(get("/api/v1/events/vesak/tours"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoContact(objectMapper.readTree(tours));
        mockMvc.perform(get("/api/v1/events/vesak/related")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/events/calendar").param("month", "2027-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.slug=='vesak')].dateStatus").exists());
        mockMvc.perform(get("/api/v1/events/calendar").param("month", "bad")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/events/vesak/interest")).andExpect(status().isUnauthorized());
    }

    @Test
    void interestIsIdempotentForASignedInUser() throws Exception {
        String token = token("events-saver@example.test", User.UserRole.USER);
        mockMvc.perform(post("/api/v1/events/vesak/interest").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.count").value(nullValue()));
        mockMvc.perform(post("/api/v1/events/vesak/interest").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true));
        mockMvc.perform(delete("/api/v1/events/vesak/interest").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false));
    }

    @Test
    void importerIsIdempotentAndKeepsExistingDates() throws Exception {
        var vesak = events.findBySlug("vesak").orElseThrow();
        String before = vesak.getOccurrences().get(0).getStartDate().toString();
        List<String> first = importer.importSeed(true, false);
        assertTrue(first.stream().anyMatch(line -> line.startsWith("create sl-v-south-africa-first-test-galle-2027")));
        events.flush();
        var again = events.findBySlug("vesak").orElseThrow();
        assertEquals(before, again.getOccurrences().get(0).getStartDate().toString());
        assertEquals("Temples, communities and local councils", again.getOrganizerName());
        var cricket = events.findBySlug("sl-v-south-africa-first-test-galle-2027").orElseThrow();
        assertEquals("EXPECTED", cricket.getOccurrences().get(0).getDateStatus().name());
        var whale = events.findBySlug("whale-watching-season-mirissa").orElseThrow();
        assertEquals("DRAFT", whale.getStatus().name());
        mockMvc.perform(get("/api/v1/events/whale-watching-season-mirissa")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/events/sl-v-south-africa-first-test-galle-2027")).andExpect(status().isOk());
        List<String> second = importer.importSeed(true, false);
        assertEquals(List.of("no changes"), second);
    }

    @Test
    void adminRejectsABadCoordinateAndAnHttpOrganiserUrl() throws Exception {
        String token = token("events-admin@example.test", User.UserRole.ADMIN);
        String body = """
                {"slug":"admin-coord-event","name":"Coord","summary":"A test event","destinationSlug":"colombo","type":"CULTURAL","tradition":"SECULAR","recurrenceType":"ONE_OFF","latitude":200,"organizerUrl":"http://example.com","sources":[{"url":"https://example.com/a","label":"Example","kind":"PRIMARY"}]}
                """;
        mockMvc.perform(post("/api/v1/admin/events").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    private void assertNoContact(JsonNode node) {
        Set<String> names = new HashSet<>();
        collect(node, names);
        for (String forbidden : FORBIDDEN) {
            assertFalse(names.contains(forbidden), forbidden);
        }
        assertFalse(node.toString().toLowerCase().contains("mailto:"));
        assertFalse(node.toString().toLowerCase().contains("tel:"));
    }

    private void collect(JsonNode node, Set<String> names) {
        if (node == null || node.isValueNode()) return;
        if (node.isArray()) {
            node.forEach(child -> collect(child, names));
            return;
        }
        Iterator<String> fields = node.fieldNames();
        while (fields.hasNext()) {
            String name = fields.next();
            names.add(name);
            collect(node.get(name), names);
        }
    }

    private String token(String email, User.UserRole role) {
        User user = users.findByEmail(email).orElseGet(() -> {
            User created = new User();
            created.setEmail(email);
            created.setPassword("test");
            created.setFirstName("Ada");
            created.setLastName("Tester");
            created.setRole(role);
            created.setIsActive(true);
            created.setIsVerified(true);
            created.setAuthProvider("LOCAL");
            return users.save(created);
        });
        return jwtService.generateTokenWithUserId(user, user.getId());
    }
}
