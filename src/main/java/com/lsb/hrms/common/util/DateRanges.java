package com.lsb.hrms.common.util;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Checks for date-range query parameters. */
public final class DateRanges {

    /** Longest range (days, both ends inclusive) a merged read accepts: one year, leap years included. */
    public static final int MAX_DAYS = 366;

    private DateRanges() {
    }

    /**
     * Fails (IllegalArgumentException, 400) when {@code to} is before {@code from} or the range is longer
     * than {@link #MAX_DAYS} days. Does nothing when either end is null.
     */
    public static void requireValid(LocalDate from, LocalDate to, String fromName, String toName) {
        if (from == null || to == null) return;
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("\"" + toName + "\" must not be before \"" + fromName + "\"");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new IllegalArgumentException("\"" + fromName + "\" to \"" + toName + "\" may span at most " + MAX_DAYS + " days");
        }
    }
}
