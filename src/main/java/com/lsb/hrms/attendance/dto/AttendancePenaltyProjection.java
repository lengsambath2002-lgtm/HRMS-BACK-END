package com.lsb.hrms.attendance.dto;

public interface AttendancePenaltyProjection {
    String getLoginId();
    Long getUserId();
    String getInternalId();
    String getDepartmentName();
    String getFullName();
    String getProfilePhoto();
    Integer getYear();
    Double getPenalty();
}
