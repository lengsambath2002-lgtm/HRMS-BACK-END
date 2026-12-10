package com.kosign.bizweb_lms.model.request;

import lombok.Data;

import java.time.LocalDate;
@Data
public class AttendanceExceptionRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
}
