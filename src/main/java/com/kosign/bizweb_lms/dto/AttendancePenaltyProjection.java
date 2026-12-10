package com.kosign.bizweb_lms.dto;

public interface AttendancePenaltyProjection {
    String getBizplayId();
    String getInternalId();
    String getDepartmentName();
    String getFullName();
    String getProfilePhoto();
    Integer getYear();
    Double getPenalty();
}
