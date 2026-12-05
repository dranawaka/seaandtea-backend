package com.seaandtea.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static com.seaandtea.entity.AgencyVocabulary.BlockType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvailabilityBlockTest {

    @Test
    void onCreateStampsCreatedAt() {
        AvailabilityBlock block = AvailabilityBlock.builder()
                .startDate(LocalDate.of(2026, 6, 1))
                .endDate(LocalDate.of(2026, 6, 3))
                .type(BlockType.LEAVE)
                .build();

        assertNull(block.getCreatedAt());
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        block.onCreate();

        assertNotNull(block.getCreatedAt());
        assertTrue(!block.getCreatedAt().isBefore(before));
    }

    @Test
    void builderKeepsTheWindowTimesAndType() {
        Guide guide = Guide.builder().id(4L).build();
        AvailabilityBlock block = AvailabilityBlock.builder()
                .id(9L)
                .guide(guide)
                .startDate(LocalDate.of(2026, 7, 10))
                .endDate(LocalDate.of(2026, 7, 12))
                .startTime(LocalTime.of(13, 0))
                .endTime(LocalTime.of(17, 30))
                .type(BlockType.ANOTHER_JOB)
                .note("Afternoon job")
                .createdByUserId(2L)
                .build();

        assertEquals(9L, block.getId());
        assertEquals(4L, block.getGuide().getId());
        assertEquals(LocalDate.of(2026, 7, 10), block.getStartDate());
        assertEquals(LocalDate.of(2026, 7, 12), block.getEndDate());
        assertEquals(LocalTime.of(13, 0), block.getStartTime());
        assertEquals(LocalTime.of(17, 30), block.getEndTime());
        assertEquals(BlockType.ANOTHER_JOB, block.getType());
        assertEquals("Afternoon job", block.getNote());
        assertEquals(2L, block.getCreatedByUserId());
    }
}
