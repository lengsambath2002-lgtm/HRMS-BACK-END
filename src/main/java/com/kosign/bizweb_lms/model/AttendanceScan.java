package com.kosign.bizweb_lms.model;

import com.kosign.bizweb_lms.model.status.ScanStatus;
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

}
