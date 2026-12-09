package com.seaandtea.agency;

import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.User;
import com.seaandtea.exception.CodedException;
import com.seaandtea.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAgencyQueueServiceTest {

    @Mock private AgencyRepository agencies;
    @Mock private AgencyMemberRepository members;
    @Mock private AgencyDocumentRepository documents;
    @Mock private AgencyAdminNoteRepository notes;
    @Mock private AuditEventRepository auditEvents;
    @Mock private TourRepository tours;
    @Mock private ReviewRepository reviews;
    @Mock private UserRepository users;
    @Mock private NotificationOutboxRepository outbox;
    @Mock private AgencyDeskService desk;
    @InjectMocks private AdminAgencyQueueService queue;

    private Agency agency;
    private User admin;

    @BeforeEach
    void setUp() {
        agency = new Agency();
        agency.setId(4L);
        agency.setName("Ceylon Crest Expeditions");
        agency.setStatus(AgencyStatus.PENDING);
        agency.setCreatedAt(LocalDateTime.now().minusDays(3));
        admin = new User();
        admin.setId(1L);
        admin.setRole(User.UserRole.ADMIN);
        admin.setFirstName("Ada");
        admin.setLastName("Admin");
        lenient().when(agencies.findById(4L)).thenReturn(Optional.of(agency));
        lenient().when(agencies.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(documents.findByAgencyId(4L)).thenReturn(List.of());
        lenient().when(documents.findByAgencyIdIn(any())).thenReturn(List.of());
        lenient().when(members.findByAgencyIdInAndStatus(any(), any())).thenReturn(List.of());
        lenient().when(members.findByAgencyIdAndStatus(any(), any())).thenReturn(List.of());
        lenient().when(tours.findByAgency_IdIn(any())).thenReturn(List.of());
        lenient().when(notes.findByAgencyIdOrderByCreatedAtAsc(any())).thenReturn(List.of());
        lenient().when(outbox.findByDedupeKey(any())).thenReturn(Optional.empty());
    }

    @Test
    void approveBlocksUntilComplianceIsAcknowledged() {
        CodedException ex = assertThrows(CodedException.class, () -> queue.approve(admin, 4L, false));
        assertEquals("VERIFICATION_GATE", ex.getCode());
        assertEquals(AgencyStatus.PENDING, agency.getStatus());
    }

    @Test
    void acknowledgeGapsApprovesAndStampsTheDecision() {
        Map<String, Object> detail = queue.approve(admin, 4L, true);
        assertEquals(AgencyStatus.VERIFIED, agency.getStatus());
        assertNotNull(agency.getVerifiedAt());
        assertNotNull(agency.getFirstDecisionAt());
        assertEquals("VERIFIED", detail.get("status"));
    }

    @Test
    void rejectRequiresAReasonCode() {
        CodedException ex = assertThrows(CodedException.class, () -> queue.reject(admin, 4L, null, "missing papers"));
        assertEquals("REASON_REQUIRED", ex.getCode());
    }

    @Test
    void suspendIsOnlyAvailableForVerifiedPartners() {
        CodedException ex = assertThrows(CodedException.class, () -> queue.suspend(admin, 4L, "SAFETY_POLICY", null));
        assertEquals("INVALID_STATUS", ex.getCode());
    }

    @Test
    void requestChangesPausesTheOverdueClock() {
        queue.requestChanges(admin, 4L, "Upload the insurance certificate");
        assertEquals(AgencyStatus.PENDING, agency.getStatus());
        assertNotNull(agency.getSlaPausedAt());
        assertNotNull(agency.getFirstDecisionAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queueCountsOverduePendingApplications() {
        when(agencies.findAll()).thenReturn(List.of(agency));
        Map<String, Object> workspace = queue.workspace(admin, "PENDING", "crest", null, null, null);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) workspace.get("agencies");
        assertEquals(1, rows.size());
        assertEquals(Boolean.TRUE, rows.get(0).get("overdue"));
        Map<String, Object> pending = (Map<String, Object>) ((Map<String, Object>) workspace.get("summary")).get("pending");
        assertEquals(1L, pending.get("total"));
        assertEquals(1L, pending.get("overdue"));
    }
}
