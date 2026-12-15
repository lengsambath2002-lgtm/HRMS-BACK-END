package com.lsb.hrms.employee.dto;

import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.schedule.model.HourSet;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.device.model.MultiDevice;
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
