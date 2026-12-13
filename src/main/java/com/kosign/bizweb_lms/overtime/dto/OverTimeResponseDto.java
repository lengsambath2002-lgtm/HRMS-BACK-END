package com.kosign.bizweb_lms.overtime.dto;

import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.org.dto.ManagerApproveLineDTO;

import com.kosign.bizweb_lms.overtime.model.OverTimeType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class OverTimeResponseDto {
    private Long id;
    private UserDto user;  // Changed from User to UserDto (includes ManagerUserDto)
    private LocalDate requestDate;
    private LocalDate overtimeDate;
    private LocalTime startTime;

    private LocalTime endTime;
    private OverTimeType overTimeType;
    private String duration;

    private String reason;
    private String status;  // Changed from OverTimeStatus to String
    private List<UserDto> approver;  // Changed from List<User> to List<UserDto>
    private UserDto referrers;  // Changed from User to UserDto
    private List<ManagerApproveLineDTO> managerApproved;
    private List<ManagerApproveLineDTO> managerRejected;

    private LocalDateTime createdDate;
    private LocalDateTime lastUpdatedDate;
}
