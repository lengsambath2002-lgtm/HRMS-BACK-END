package com.kosign.bizweb_lms.employee.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserDetailPayload {
    private String department;
    private String departmentId;
    private String position;
    private String phoneNumber;
    private String username;
    private String email;
    private String company;
    private String fullName;
    private String profile;
}

