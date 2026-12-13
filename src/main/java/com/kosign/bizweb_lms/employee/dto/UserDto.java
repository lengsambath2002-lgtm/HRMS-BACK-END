package com.kosign.bizweb_lms.employee.dto;

import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.device.model.MultiDevice;
import lombok.Data;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Data
public class UserDto {
    private Long id;
    private String name;
    private String fullName;
    private String loginId;
    private Set<Role> role= new HashSet<>();
    private String email;
    private String internal_id;
    private String etrDT;
    private String phone;
    private String profilePhoto;
    private Department department;
    private String position;
    private String jobType;
    private HourSet defaultWorkHour;
    private ManagerUserDto managerUserDto;
    private String updatedBy;
    private LocalDate updatedAd;
    private String availableChecking;
    private String activeStatus;
    private MultiDevice multiDevices;


}
