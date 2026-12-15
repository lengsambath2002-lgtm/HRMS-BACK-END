package com.lsb.hrms.leave.dto;

import com.lsb.hrms.employee.dto.UserDto;

import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.schedule.model.WorkShift;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;


@AllArgsConstructor
@NoArgsConstructor
@Data
public class LeaveByUserListDTO {
    private Long leaveId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private Double workDayFraction;
    private LeaveStatus status;
    private UserDto user;
    private WorkShift startShift;
    private WorkShift endShift;
}
