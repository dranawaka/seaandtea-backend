package com.seaandtea.agency;

import com.seaandtea.entity.AvailabilityBlock;
import com.seaandtea.entity.Booking;
import com.seaandtea.entity.Booking.BookingStatus;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.AvailabilityBlockRepository;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.BookingSplitRepository;
import com.seaandtea.repository.GuideLicenceRepository;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.ReviewRepository;
import com.seaandtea.service.FileUploadService;
import com.seaandtea.service.SplitRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.seaandtea.entity.AgencyVocabulary.BlockType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuideDeskAvailabilityTest {

    @Mock
    private GuideRepository guides;

    @Mock
    private BookingRepository bookings;

    @Mock
    private BookingSplitRepository splits;

    @Mock
    private AvailabilityBlockRepository blocks;

    @Mock
    private ReviewRepository reviews;

    @Mock
    private GuideLicenceRepository licences;

    @Mock
    private SplitRecorder splitRecorder;

    @Mock
    private FileUploadService uploads;

    @Mock
    private AgencyAccessService access;

    @InjectMocks
    private GuideDeskService desk;

    private User user;
    private Guide guide;

    @BeforeEach
    void setUp() {
        user = User.builder().id(7L).email("guide@example.com").firstName("Ama").lastName("Perera").build();
        guide = Guide.builder().id(3L).user(user).build();
    }

    @Test
    void addBlockDefaultsTypeAndFlagsAConfirmedOverlap() {
        LocalDate start = LocalDate.of(2026, 4, 10);
        LocalDate end = LocalDate.of(2026, 4, 12);
        Booking confirmed = Booking.builder().id(1L).status(BookingStatus.CONFIRMED).bookingDate(start).build();
        Booking pending = Booking.builder().id(2L).status(BookingStatus.PENDING).bookingDate(end).build();

        when(guides.findByUserId(7L)).thenReturn(Optional.of(guide));
        when(blocks.save(any())).thenAnswer(invocation -> {
            AvailabilityBlock saved = invocation.getArgument(0);
            saved.setId(44L);
            return saved;
        });
        when(bookings.findByGuideId(3L)).thenReturn(List.of(pending, confirmed));

        Map<String, Object> body = desk.addBlock(user, start, end, null, null, null, "Family");

        ArgumentCaptor<AvailabilityBlock> captor = ArgumentCaptor.forClass(AvailabilityBlock.class);
        verify(blocks).save(captor.capture());
        AvailabilityBlock saved = captor.getValue();
        assertEquals(guide, saved.getGuide());
        assertEquals(start, saved.getStartDate());
        assertEquals(end, saved.getEndDate());
        assertEquals(BlockType.OTHER, saved.getType());
        assertEquals("Family", saved.getNote());
        assertEquals(7L, saved.getCreatedByUserId());
        assertEquals(44L, body.get("id"));
        assertEquals("OTHER", body.get("type"));
        assertTrue((Boolean) body.get("overlapsBooking"));
    }

    @Test
    void addBlockKeepsAnExplicitTypeWhenNothingConfirmedOverlaps() {
        LocalDate start = LocalDate.of(2026, 4, 10);
        LocalDate end = LocalDate.of(2026, 4, 10);
        Booking outside = Booking.builder()
                .id(5L)
                .status(BookingStatus.CONFIRMED)
                .bookingDate(start.minusDays(1))
                .build();
        Booking undated = Booking.builder().id(6L).status(BookingStatus.CONFIRMED).build();

        when(guides.findByUserId(7L)).thenReturn(Optional.of(guide));
        when(blocks.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(bookings.findByGuideId(3L)).thenReturn(List.of(outside, undated));

        Map<String, Object> body = desk.addBlock(
                user, start, end, LocalTime.of(9, 0), LocalTime.of(12, 0), "ANOTHER_JOB", null);

        assertEquals("ANOTHER_JOB", body.get("type"));
        assertEquals(LocalTime.of(9, 0), body.get("startTime"));
        assertEquals(LocalTime.of(12, 0), body.get("endTime"));
        assertFalse((Boolean) body.get("overlapsBooking"));
    }

    @Test
    void addBlockRejectsABadRangeBeforeSaving() {
        when(guides.findByUserId(7L)).thenReturn(Optional.of(guide));

        assertThrows(IllegalArgumentException.class,
                () -> desk.addBlock(user, LocalDate.of(2026, 4, 12), LocalDate.of(2026, 4, 10), null, null, "LEAVE", null));
        assertThrows(IllegalArgumentException.class,
                () -> desk.addBlock(user, null, LocalDate.of(2026, 4, 10), null, null, "LEAVE", null));
        assertThrows(IllegalArgumentException.class,
                () -> desk.addBlock(user, LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 10), null, null, "NOT_A_TYPE", null));

        verify(blocks, never()).save(any());
    }

    @Test
    void deleteBlockRemovesOnlyTheOwnersBlock() {
        AvailabilityBlock mine = AvailabilityBlock.builder()
                .id(15L)
                .guide(guide)
                .startDate(LocalDate.of(2026, 4, 1))
                .endDate(LocalDate.of(2026, 4, 1))
                .type(BlockType.PERSONAL)
                .build();
        Guide other = Guide.builder().id(99L).build();
        AvailabilityBlock theirs = AvailabilityBlock.builder()
                .id(16L)
                .guide(other)
                .startDate(LocalDate.of(2026, 4, 2))
                .endDate(LocalDate.of(2026, 4, 2))
                .type(BlockType.LEAVE)
                .build();

        when(guides.findByUserId(7L)).thenReturn(Optional.of(guide));
        when(blocks.findById(15L)).thenReturn(Optional.of(mine));
        when(blocks.findById(16L)).thenReturn(Optional.of(theirs));
        when(blocks.findById(404L)).thenReturn(Optional.empty());

        desk.deleteBlock(user, 15L);
        verify(blocks).delete(mine);

        assertThrows(AccessDeniedException.class, () -> desk.deleteBlock(user, 16L));
        assertThrows(ResourceNotFoundException.class, () -> desk.deleteBlock(user, 404L));
        verify(blocks, never()).delete(theirs);
    }

    @Test
    void calendarReturnsBlocksInsideTheRequestedWindow() {
        LocalDate from = LocalDate.of(2026, 3, 1);
        LocalDate to = LocalDate.of(2026, 3, 31);
        AvailabilityBlock block = AvailabilityBlock.builder()
                .id(8L)
                .guide(guide)
                .startDate(LocalDate.of(2026, 3, 4))
                .endDate(LocalDate.of(2026, 3, 6))
                .type(BlockType.LEAVE)
                .note("Holiday")
                .build();

        when(guides.findByUserId(7L)).thenReturn(Optional.of(guide));
        when(bookings.findByGuideId(3L)).thenReturn(List.of());
        when(bookings.findByAssignedGuideId(3L)).thenReturn(List.of());
        when(blocks.findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(3L, from, to))
                .thenReturn(List.of(block));

        Map<String, Object> calendar = desk.calendar(user, from, to);

        assertEquals(List.of(), calendar.get("bookings"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> listed = (List<Map<String, Object>>) calendar.get("blocks");
        assertEquals(1, listed.size());
        assertEquals(8L, listed.get(0).get("id"));
        assertEquals(LocalDate.of(2026, 3, 4), listed.get(0).get("startDate"));
        assertEquals(LocalDate.of(2026, 3, 6), listed.get(0).get("endDate"));
        assertEquals("LEAVE", listed.get(0).get("type"));
        assertEquals("Holiday", listed.get(0).get("note"));
    }
}
