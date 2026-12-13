package com.kosign.bizweb_lms.attendance.dto;

public interface AttendanceMetricsProjection {
    Long getUserId();
    int getTotalLate00();
    int getTotalLate15();
    int getTotalLateHour();
    int getMissingScan();
    int getTotalLateYear();
}
