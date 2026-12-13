package com.kosign.bizweb_lms.summary.dto;

import lombok.Data;

import java.util.Map;

@Data
public class SummaryDTO {
    private int attendanceCount;
    private Map<String, Object> leaveBalances;
    // Overtime information is available via separate endpoint: GET /summary/overtime_balance
    // Announcements are available via separate endpoint: GET /summary/announcements
}
