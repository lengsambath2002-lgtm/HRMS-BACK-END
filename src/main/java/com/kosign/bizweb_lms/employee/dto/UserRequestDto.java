package com.kosign.bizweb_lms.employee.dto;

import com.kosign.bizweb_lms.employee.model.User;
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
