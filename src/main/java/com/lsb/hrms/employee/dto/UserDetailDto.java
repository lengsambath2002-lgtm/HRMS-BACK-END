package com.lsb.hrms.employee.dto;

import com.lsb.hrms.schedule.model.HourSet;
import com.lsb.hrms.employee.model.Role;
import lombok.Data;

@Data
public class UserDetailDto {
    private Long id;
    private String name;
    private String fullName;
    private String email;
    private String phone;
    private String department;
    private String position;
//    private Date hiredDate;
    private Role roles;
    private String profilePhoto;
    private String loginId;
    private String organization;
//    private String workHour;
    private HourSet defaultWorkHour;
}