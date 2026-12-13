package com.kosign.bizweb_lms.attendance.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public interface AttendanceDailySummaryDtoInjection {
    Long getId();
    String getDate();
    String getLoginId();
    String getInternalId();
    String getDepartmentName();
    String getFullName();
    String getStartWorkTime();
    String getEndWorkTime();
    String getCheckin();
    String getCheckout();
    Integer getLateIn();
    Integer getMissIn();
    Integer getEarlyOut();
    Integer getMissOut();
    String getLateTime();       // these are returned as HH:MM:SS strings
    String getEarlyOutTime();
    String getExpDay();
    String getReason();
    String getDayName();
    String getDayOfWeek();
    String getHolidays();
}
