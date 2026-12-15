package com.lsb.hrms.checkin.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class MachineSyncPeriodTest {

    private final LocalDate today = LocalDate.of(2026, 12, 14);

    @Test
    void weekIsTheLastSevenDays() {
        assertEquals(LocalDate.of(2026, 12, 8), MachineSyncService.since("WEEK", today));
        assertEquals(LocalDate.of(2026, 12, 8), MachineSyncService.since(null, today));
    }

    @Test
    void monthGoesBackToTheSameDayLastMonth() {
        assertEquals(LocalDate.of(2026, 11, 14), MachineSyncService.since("month", today));
    }

    @Test
    void yearStartsOnTheFirstOfJanuary() {
        assertEquals(LocalDate.of(2026, 1, 1), MachineSyncService.since("YEAR", today));
    }

    @Test
    void otherPeriodsAreRefused() {
        assertThrows(RuntimeException.class, () -> MachineSyncService.since("DECADE", today));
    }
}
