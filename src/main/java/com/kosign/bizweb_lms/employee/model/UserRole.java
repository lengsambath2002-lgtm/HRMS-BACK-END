package com.kosign.bizweb_lms.employee.model;

import com.kosign.bizweb_lms.employee.model.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserRole {
    private Set<Role> roles;


}
