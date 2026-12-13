package com.kosign.bizweb_lms.attendance.model;

import com.kosign.bizweb_lms.attendance.model.ScanStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;

import java.time.LocalTime;

@Embeddable
@Data
@RequiredArgsConstructor
@AllArgsConstructor
public class AttendanceScan {
    @Column(name = "scan_time", nullable = false)
    private LocalTime scanTime;
    private ScanStatus scanStatus;

    /** How the punch arrived: MOBILE, QR, MACHINE, WEB (null for older punches). */
    @Column(name = "source", length = 20)
    private String source;

    /** Which work location or machine took it (name, for the record). */
    @Column(name = "source_ref", length = 120)
    private String sourceRef;

    public AttendanceScan(LocalTime scanTime, ScanStatus scanStatus) {
        this.scanTime = scanTime;
        this.scanStatus = scanStatus;
    }

}
