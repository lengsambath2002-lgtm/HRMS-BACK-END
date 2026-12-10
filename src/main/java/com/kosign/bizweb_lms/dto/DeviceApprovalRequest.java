package com.kosign.bizweb_lms.dto;

import lombok.Data;

@Data
public class DeviceApprovalRequest {
    private String deviceId;
    private Long userId;
    private boolean approved;
}
