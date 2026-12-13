package com.kosign.bizweb_lms.employee.dto;

import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.employee.model.Role;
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