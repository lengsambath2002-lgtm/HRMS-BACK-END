package com.kosign.bizweb_lms.model.request;

import lombok.Data;

@Data
public class AssignManagerLevelRequest {
    private String managerLoginId;
    private Integer level; // HR decides
}
