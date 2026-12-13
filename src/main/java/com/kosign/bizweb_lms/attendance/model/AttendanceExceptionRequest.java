package com.kosign.bizweb_lms.attendance.model;

import lombok.Data;

import java.time.LocalDate;
@Data
public class AttendanceExceptionRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
}
