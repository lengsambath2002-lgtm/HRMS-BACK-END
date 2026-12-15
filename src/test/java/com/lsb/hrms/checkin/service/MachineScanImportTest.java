package com.lsb.hrms.checkin.service;

import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.attendance.model.AttendanceScan;
import com.lsb.hrms.attendance.model.ScanStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MachineScanImportTest {

    private static LocalTime t(String s) {
        return LocalTime.parse(s);
    }

    @Test
    void firstPunchChecksInLaterOnesCheckOut() {
        Attendance a = new Attendance();
        int n = CheckInService.addMachineScans(a, List.of(t("17:30:00"), t("08:01:30")), "F09/ID", 60);
        assertEquals(2, n);
        assertEquals(t("08:01:30"), a.getScans().get(0).getScanTime());
        assertEquals(ScanStatus.CHECK_IN, a.getScans().get(0).getScanStatus());
        assertEquals(ScanStatus.CHECK_OUT, a.getScans().get(1).getScanStatus());
        assertEquals("MACHINE", a.getScans().get(0).getSource());
    }

    @Test
    void readingTheSamePunchesAgainAddsNothing() {
        Attendance a = new Attendance();
        List<LocalTime> day = List.of(t("08:01:30"), t("08:01:40"), t("17:30:00"));
        assertEquals(2, CheckInService.addMachineScans(a, day, "F09/ID", 60)); // 08:01:40 is a double tap
        assertEquals(0, CheckInService.addMachineScans(a, day, "F09/ID", 60));
        assertEquals(2, a.getScans().size());
    }

    @Test
    void anEarlierMachinePunchBecomesTheCheckIn() {
        Attendance a = new Attendance();
        a.getScans().add(new AttendanceScan(t("09:15:00"), ScanStatus.CHECK_IN, "MOBILE", "HQ"));
        assertEquals(1, CheckInService.addMachineScans(a, List.of(t("08:00:00")), "F09/ID", 60));
        assertEquals(ScanStatus.CHECK_IN, a.getScans().get(0).getScanStatus());
        assertEquals(t("08:00:00"), a.getScans().get(0).getScanTime());
        assertEquals(ScanStatus.CHECK_OUT, a.getScans().get(1).getScanStatus());
    }
}
