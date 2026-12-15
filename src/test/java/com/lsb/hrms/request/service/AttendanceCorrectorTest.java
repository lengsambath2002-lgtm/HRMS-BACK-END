package com.lsb.hrms.request.service;

import com.lsb.hrms.attendance.model.AttendanceScan;
import com.lsb.hrms.attendance.model.ScanStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceCorrectorTest {

    private static AttendanceScan scan(String t, ScanStatus s) {
        return new AttendanceScan(LocalTime.parse(t), s, "MOBILE", null);
    }

    @Test
    void forgottenCheckInBecomesTheFirstPunch() {
        // only one punch at 18:00, which counted as the check-in
        List<AttendanceScan> out = AttendanceCorrector.correct(List.of(scan("18:00", ScanStatus.CHECK_IN)),
                LocalTime.of(8, 0), null, "Request #1");
        assertThat(out).extracting(AttendanceScan::getScanTime).containsExactly(LocalTime.of(8, 0), LocalTime.of(18, 0));
        assertThat(out).extracting(AttendanceScan::getScanStatus).containsExactly(ScanStatus.CHECK_IN, ScanStatus.CHECK_OUT);
        assertThat(out.get(0).getSource()).isEqualTo(AttendanceCorrector.SOURCE);
    }

    @Test
    void correctedTimesReplacePunchesOutsideThem() {
        List<AttendanceScan> out = AttendanceCorrector.correct(List.of(
                        scan("09:30", ScanStatus.CHECK_IN), scan("12:00", ScanStatus.CHECK_OUT), scan("21:00", ScanStatus.CHECK_OUT)),
                LocalTime.of(8, 0), LocalTime.of(17, 30), "Request #2");
        assertThat(out).extracting(AttendanceScan::getScanTime)
                .containsExactly(LocalTime.of(8, 0), LocalTime.of(9, 30), LocalTime.of(12, 0), LocalTime.of(17, 30));
        assertThat(out.get(0).getScanStatus()).isEqualTo(ScanStatus.CHECK_IN);
    }

    @Test
    void anEmptyDayGetsTheCorrectedPunches() {
        List<AttendanceScan> out = AttendanceCorrector.correct(List.of(), null, LocalTime.of(17, 0), "Request #3");
        assertThat(out).hasSize(1);
        assertThat(out.get(0).getScanStatus()).isEqualTo(ScanStatus.CHECK_IN);
    }
}
