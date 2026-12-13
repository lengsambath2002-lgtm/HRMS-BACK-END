package com.kosign.bizweb_lms.leave.dto;

import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.org.dto.ManagerApproveLineDTO;

import com.kosign.bizweb_lms.schedule.model.WorkShift;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class LeaveResponseDTO {
    private Long id;
    private UserDto user;  // Changed from User to UserDto (includes ManagerUserDto)
    private String leaveTypeId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private String status;
    private LocalDate appliedDate;
    private WorkShift startShift;
    private String startShiftName;
    private WorkShift endShift;
    private String endShiftName;
    private List<ManagerApproveLineDTO> managerApproved;
    private List<ManagerApproveLineDTO> managerRejected;
    private Double workDayFraction;
    private String file;
    private List<UserDto> approver;  // Changed from List<User> to List<UserDto>
    private UserDto referrers;  // Changed from User to UserDto
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}