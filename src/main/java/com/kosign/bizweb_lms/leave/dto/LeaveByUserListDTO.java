package com.kosign.bizweb_lms.leave.dto;

import com.kosign.bizweb_lms.employee.dto.UserDto;

import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.schedule.model.WorkShift;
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
