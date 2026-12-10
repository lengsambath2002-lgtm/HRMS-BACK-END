package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.HourSet;
import com.kosign.bizweb_lms.model.status.Role;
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
    private String bizplayId;
    private String organization;
//    private String workHour;
    private HourSet defaultWorkHour;
}