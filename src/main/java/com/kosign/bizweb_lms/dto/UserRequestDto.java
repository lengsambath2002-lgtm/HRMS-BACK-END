package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.User;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserRequestDto {
    private User approverBizplayId;
    private String approverRemark;
    private User referrerBizplayId;
    private String reffererRemark;
}
