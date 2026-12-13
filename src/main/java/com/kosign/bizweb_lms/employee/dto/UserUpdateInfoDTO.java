package com.kosign.bizweb_lms.employee.dto;

import com.kosign.bizweb_lms.employee.model.TopikLevel;
import com.kosign.bizweb_lms.attendance.model.AttendanceExceptionRequest;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * Data Transfer Object for user information update requests
 */

@Data
public class UserUpdateInfoDTO {
    private LocalDate hiredDate;
    // Basic profile, maintained in HRMS (null = leave unchanged)
    private String fullName;
    private String email;
    private String phone;
    private String position;
    private Long departmentId;
    private String organizationId;
    private Long contractId;
    private String remark;
    private List<String> roles;
    private Double annualLeaveAvailable;
    private List<Long> managerIds;
    private TopikLevel topikLevel;
    private String internalId;
    private String edu;
    private String khmerName;
    private String koreanName;
    private String gender;
    private String dateOfBirth;
    private String workHour;
    private List<AttendanceExceptionRequest> attendanceExceptions; // Add this field

}
