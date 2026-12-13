package com.kosign.bizweb_lms.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AttendanceDailySummaryDto {
    private Long id;
    private String date;
    private String loginId;
    private String internalId;
    private String departmentName;
    private String fullName;
    private String startTime;
    private String endTime;
    private String checkIn;
    private String checkOut;
    private Integer lateIn;
    private Integer missIn;
    private Integer earlyOut;
    private Integer missOut;
    private String lateTime;
    private String earlyOutTime;
    private String expDay;
    private String reason;
    private String dayName;
    private String dayOfWeek;
    private String holiday;
}
