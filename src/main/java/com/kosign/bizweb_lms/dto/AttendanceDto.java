package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.AttendanceScan;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class AttendanceDto {
    private long id;
    private String  userName;
    private ManagerUserDto managerUserDto;
    private LocalDate date;
    private List<AttendanceScan> scans;
}
