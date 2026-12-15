package com.lsb.hrms.common.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateRangesTest {

    @Test
    void aWholeLeapYearIsAllowedOneDayMoreIsNot() {
        assertThatCode(() -> DateRanges.requireValid(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31), "from", "to"))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> DateRanges.requireValid(LocalDate.of(2028, 1, 1), LocalDate.of(2029, 1, 1), "from", "to"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reversedRangeIsRefusedAndOpenEndsAreIgnored() {
        assertThatThrownBy(() -> DateRanges.requireValid(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), "from", "to"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatCode(() -> DateRanges.requireValid(null, LocalDate.of(2026, 1, 1), "from", "to")).doesNotThrowAnyException();
    }
}
