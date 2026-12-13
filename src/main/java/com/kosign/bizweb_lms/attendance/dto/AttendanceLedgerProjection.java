package com.kosign.bizweb_lms.attendance.dto;

public interface AttendanceLedgerProjection {
    String getLoginId();
    String getInternalId();
    String getDepartmentName();
    String getFullName();
    String getProfilePhoto();

    Integer getTotLate1_5();
    String getTotLateTime1_5();

    Integer getTotLate5_15();
    String getTotLateTime5_15();

    Integer getTotLate15_60();
    String getTotLateTime15_60();

    Integer getTotLateInRank60Over();
    String getTotLateTime60Over();

    Integer getTotMissIn();
    Integer getTotEarlyOut();
    Integer getTotMissOut();
    String getTotEarlyOutTime();
    
    Integer getTotEarlyOut1_5();
    String getTotEarlyOutTime1_5();
    
    Integer getTotEarlyOut5_15();
    String getTotEarlyOutTime5_15();
    
    Integer getTotEarlyOut15_60();
    String getTotEarlyOutTime15_60();
    
    Integer getTotEarlyOutOver_60();
    String getTotEarlyOutTimeOver_60();

    Double getTotPenalty();
}
