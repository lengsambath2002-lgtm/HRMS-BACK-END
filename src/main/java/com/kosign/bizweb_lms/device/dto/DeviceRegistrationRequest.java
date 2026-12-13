package com.kosign.bizweb_lms.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DeviceRegistrationRequest {

    @NotNull(message = "User ID is required")
    private Long userId;

    @NotBlank(message = "Device ID is required")
    private String deviceId;

    private String osType;
    private String model;
    private String osVersion;
}

