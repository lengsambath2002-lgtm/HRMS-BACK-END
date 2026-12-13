package com.kosign.bizweb_lms.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AttendanceLedgerDto {
    private String loginId;
    private String internalId;
    private String departmentName;
    private String fullName;
    private String profilePhoto;
    private Integer totLateIn1_5;
    private String totLateTime1_5;
    private Integer totLateIn5_15;
    private String totLateTime5_15;
    private Integer totLateIn15_60;
    private String totLateTime15_60;
    private Integer totLateInOver_60;
    private String totLateTimeOver_60;
    private Integer totMissIn;
    private Integer totEarlyOut1_5;
    private String totEarlyOutTime1_5;
    private Integer totEarlyOut5_15;
    private String totEarlyOutTime5_15;
    private Integer totEarlyOut15_60;
    private String totEarlyOutTime15_60;
    private Integer totEarlyOutOver_60;
    private String totEarlyOutTimeOver_60;
    private Integer totEarlyOut;
    private Integer totMissOut;
    private String totEarlyOutTime;
    private Double totPenalty;
}

