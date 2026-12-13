package com.kosign.bizweb_lms.employee.dto;

import com.kosign.bizweb_lms.employee.model.User;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class ManageUserSummary {

    private Long userId;
    private String userName;
    private String loginId;
    private List<ManagerDto> managers;
    private String approverRemark;
    private User referrerLoginId;
    private String reffererRemark;
}
