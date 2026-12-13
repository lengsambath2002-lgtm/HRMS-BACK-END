package com.kosign.bizweb_lms.employee.dto;

import lombok.Data;

@Data
public class UserUpdateDto {
    private String name;
    private String fullName;
    private String lastName;
    private String email;
    private String phone;
    private Long departmentId;
//    private Long positionId;
    private String position;
    private Long default_work_id;
}