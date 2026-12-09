package com.seaandtea.service;

import com.seaandtea.dto.AvailabilityDayResponse;
import com.seaandtea.entity.AvailabilityBlock;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.Tour;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.AvailabilityBlockRepository;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static com.seaandtea.entity.AgencyVocabulary.BlockType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceAvailabilityTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private TourRepository tourRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AvailabilityBlockRepository availabilityBlockRepository;

    @Mock
    private SplitRecorder splitRecorder;

    @InjectMocks
    private BookingService bookingService;

    private Guide guide;
    private Tour tour;

    @BeforeEach
    void setUp() {
        guide = Guide.builder().id(4L).build();
        tour = Tour.builder()
                .id(8L)
                .guide(guide)
                .isActive(true)
                .maxGroupSize(6)
                .departureTime(LocalTime.of(8, 30))
                .build();
    }

    @Test
    void blockedDaysHaveNoSpotsAndBookedDaysReduceCapacity() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2026, 8, 4);
        AvailabilityBlock leave = AvailabilityBlock.builder()
                .startDate(LocalDate.of(2026, 8, 2))
                .endDate(LocalDate.of(2026, 8, 3))
                .startTime(LocalTime.of(14, 0))
                .endTime(LocalTime.of(16, 0))
                .type(BlockType.LEAVE)
                .build();

        when(tourRepository.findById(8L)).thenReturn(Optional.of(tour));
        when(bookingRepository.sumPeopleBetween(eq(8L), eq(start), eq(end), any()))
                .thenReturn(List.<Object[]>of(new Object[]{start, 2}, new Object[]{LocalDate.of(2026, 8, 2), 5}));
        when(availabilityBlockRepository.findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(4L, start, end))
                .thenReturn(List.of(leave));

        List<AvailabilityDayResponse> days = bookingService.getAvailability(8L, start, end);

        assertEquals(4, days.size());
        assertEquals(4, days.get(0).getRemainingSpots());
        assertEquals(0, days.get(1).getRemainingSpots());
        assertEquals(0, days.get(2).getRemainingSpots());
        assertEquals(6, days.get(3).getRemainingSpots());
        assertEquals(LocalTime.of(8, 30), days.get(0).getDepartureTime());
    }

    @Test
    void blockEdgesAreInclusiveAndOverbookingFloorsAtZero() {
        LocalDate day = LocalDate.of(2026, 9, 1);
        AvailabilityBlock block = AvailabilityBlock.builder()
                .startDate(day)
                .endDate(day)
                .type(BlockType.PERSONAL)
                .build();
        tour.setMaxGroupSize(null);

        when(tourRepository.findById(8L)).thenReturn(Optional.of(tour));
        when(bookingRepository.sumPeopleBetween(eq(8L), eq(day), eq(day), any()))
                .thenReturn(List.<Object[]>of(new Object[]{day, null}));
        when(availabilityBlockRepository.findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(4L, day, day))
                .thenReturn(List.of(block));

        List<AvailabilityDayResponse> blocked = bookingService.getAvailability(8L, day, day);
        assertEquals(0, blocked.get(0).getRemainingSpots());

        when(availabilityBlockRepository.findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(4L, day, day))
                .thenReturn(List.of());
        when(bookingRepository.sumPeopleBetween(eq(8L), eq(day), eq(day), any()))
                .thenReturn(List.<Object[]>of(new Object[]{day, 12}));

        List<AvailabilityDayResponse> full = bookingService.getAvailability(8L, day, day);
        assertEquals(0, full.get(0).getRemainingSpots());
        assertEquals(LocalTime.of(8, 30), full.get(0).getDepartureTime());
    }

    @Test
    void missingGuideSkipsBlocksAndUsesDefaults() {
        tour.setGuide(null);
        tour.setMaxGroupSize(0);
        tour.setDepartureTime(null);
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = start.plusDays(200);

        when(tourRepository.findById(8L)).thenReturn(Optional.of(tour));
        when(bookingRepository.sumPeopleBetween(eq(8L), eq(start), any(), any())).thenReturn(List.of());

        List<AvailabilityDayResponse> days = bookingService.getAvailability(8L, start, end);

        assertEquals(93, days.size());
        assertEquals(start.plusDays(92), days.get(days.size() - 1).getDate());
        assertEquals(10, days.get(0).getRemainingSpots());
        assertEquals(LocalTime.of(9, 0), days.get(0).getDepartureTime());
        verify(availabilityBlockRepository, never())
                .findByGuideIdAndEndDateGreaterThanEqualAndStartDateLessThanEqual(any(), any(), any());
    }

    @Test
    void rejectsAnInvertedRangeAndAMissingTour() {
        when(tourRepository.findById(8L)).thenReturn(Optional.of(tour));
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.getAvailability(8L, LocalDate.of(2026, 5, 2), LocalDate.of(2026, 5, 1)));

        tour.setIsActive(false);
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.getAvailability(8L, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 2)));

        when(tourRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.getAvailability(99L, null, null));
    }
}
