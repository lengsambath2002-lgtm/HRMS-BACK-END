package com.kosign.bizweb_lms.device.controller;

import com.kosign.bizweb_lms.device.dto.DeviceRegistrationRequest;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.device.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/device")
@RequiredArgsConstructor

public class DeviceController {
    private final DeviceService deviceService;

    @PostMapping("/mob/register-device")
    @Operation(summary = "Register mobile device", description = "Registers a mobile device for push notifications")
    public ResponseEntity<ApiResponse<?>> registerDevice(@RequestBody DeviceRegistrationRequest request) {
        ApiResponse<?> serviceResponse = deviceService.registerDevice(request);
        return ResponseEntity.ok(serviceResponse);
    }
}
