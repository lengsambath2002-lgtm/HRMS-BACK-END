package com.kosign.bizweb_lms.model.request;

import lombok.Data;

@Data
public class AssignManagerLevelRequest {
    private String managerBizplayId;
    private Integer level; // HR decides
}
