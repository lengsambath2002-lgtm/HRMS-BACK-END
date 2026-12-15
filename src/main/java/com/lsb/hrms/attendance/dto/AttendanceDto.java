package com.lsb.hrms.attendance.dto;

import com.lsb.hrms.employee.dto.ManagerUserDto;

import com.lsb.hrms.attendance.model.AttendanceScan;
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
