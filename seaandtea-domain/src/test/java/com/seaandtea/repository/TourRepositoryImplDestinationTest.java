package com.seaandtea.repository;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourRepositoryImplDestinationTest {

    @Test
    void matchesACityInTheMiddleOfACommaSeparatedList() {
        String clause = TourRepositoryImpl.destinationMatch("t");
        assertTrue(clause.contains("CONCAT(CONCAT('%, ', :destination), ',%')"));
        assertFalse(clause.contains("CONCAT('%, ', :destination, ',%')"));
        assertTrue(clause.contains("CONCAT(CONCAT('%(', :destination), ')%')"));
        assertTrue(clause.contains("LOWER(t.destination)"));
    }
}
