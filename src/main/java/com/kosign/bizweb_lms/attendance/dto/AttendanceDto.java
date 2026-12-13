package com.kosign.bizweb_lms.attendance.dto;

import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;

import com.kosign.bizweb_lms.attendance.model.AttendanceScan;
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
