package com.lsb.hrms.employee.dto;

import com.lsb.hrms.employee.model.User;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserRequestDto {
    private User approverLoginId;
    private String approverRemark;
    private User referrerLoginId;
    private String reffererRemark;
}
