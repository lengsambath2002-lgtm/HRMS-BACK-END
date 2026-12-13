package com.kosign.bizweb_lms.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
@AllArgsConstructor
@NoArgsConstructor
@Data
public class RegisterDeviceTokenReq {
    private String deviceToken;
    private Long userId;
    private String osType;
    private String model;
    private String osVersion;
}
