package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.User;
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
    private String bizplayId;
    private List<ManagerDto> managers;
    private String approverRemark;
    private User referrerBizplayId;
    private String reffererRemark;
}
