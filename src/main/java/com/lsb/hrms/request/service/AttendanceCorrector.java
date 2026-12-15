package com.lsb.hrms.request.service;

import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.attendance.model.AttendanceScan;
import com.lsb.hrms.attendance.model.ScanStatus;
import com.lsb.hrms.attendance.repository.AttendanceRepository;
import com.lsb.hrms.employee.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Applies an approved attendance correction: the corrected check-in becomes the day's first punch and the
 * corrected check-out its last (punches outside them are dropped). Added punches have source CORRECTION,
 * so the record shows where they came from.
 */
@Component
@RequiredArgsConstructor
public class AttendanceCorrector {

    public static final String SOURCE = "CORRECTION";

    private final AttendanceRepository attendanceRepository;

    /** Returns a short note of what changed, kept on the request. */
    public String apply(User user, LocalDate day, LocalTime checkIn, LocalTime checkOut, String ref) {
        Attendance att = attendanceRepository.findByUserAndDate(user, day).orElseGet(() -> {
            Attendance a = new Attendance();
            a.setUser(user);
            a.setDate(day);
            return a;
        });
        String before = span(att.getScans());
        List<AttendanceScan> scans = correct(att.getScans(), checkIn, checkOut, ref);
        att.getScans().clear();
        att.getScans().addAll(scans);
        attendanceRepository.save(att);
        return "Attendance on " + day + ": " + span(scans) + " (was " + before + ")";
    }

    /** The day's punches after the correction, in time order; the first is the check-in. */
    static List<AttendanceScan> correct(List<AttendanceScan> current, LocalTime checkIn, LocalTime checkOut, String ref) {
        List<AttendanceScan> out = new ArrayList<>();
        for (AttendanceScan s : current) {
            LocalTime t = s.getScanTime();
            if (checkIn != null && t.isBefore(checkIn)) continue;
            if (checkOut != null && t.isAfter(checkOut)) continue;
            if ((checkIn != null && t.equals(checkIn)) || (checkOut != null && t.equals(checkOut))) continue;
            out.add(new AttendanceScan(t, s.getScanStatus(), s.getSource(), s.getSourceRef()));
        }
        if (checkIn != null) out.add(new AttendanceScan(checkIn, ScanStatus.CHECK_IN, SOURCE, ref));
        if (checkOut != null) out.add(new AttendanceScan(checkOut, ScanStatus.CHECK_OUT, SOURCE, ref));
        out.sort(Comparator.comparing(AttendanceScan::getScanTime));
        for (int i = 0; i < out.size(); i++) out.get(i).setScanStatus(i == 0 ? ScanStatus.CHECK_IN : ScanStatus.CHECK_OUT);
        return out;
    }

    private static String span(List<AttendanceScan> scans) {
        if (scans == null || scans.isEmpty()) return "no punches";
        LocalTime first = scans.stream().map(AttendanceScan::getScanTime).min(LocalTime::compareTo).orElse(null);
        LocalTime last = scans.stream().map(AttendanceScan::getScanTime).max(LocalTime::compareTo).orElse(null);
        return scans.size() == 1 ? "in " + first : "in " + first + ", out " + last;
    }
}
