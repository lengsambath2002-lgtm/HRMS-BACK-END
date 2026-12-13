package com.kosign.bizweb_lms.device.controller;

import com.kosign.bizweb_lms.device.dto.DeviceApprovalRequest;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.device.service.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/device-management")
@RequiredArgsConstructor
public class AdminDeviceManagementController {
    private final DeviceService deviceService;

    @PostMapping("/process-approval")
    @Operation(summary = "Process device approval", description = "Processes approval or rejection of a device registration request")
    public ResponseEntity<ApiResponse<?>> processDeviceApproval(@RequestBody DeviceApprovalRequest request) {
        ApiResponse<?> serviceResponse = deviceService.processDeviceApproval(request);
        return ResponseEntity.ok(serviceResponse);
    }

    @GetMapping("/pending-approvals")
    @Operation(summary = "Get pending device approvals", description = "Retrieves all device registration requests pending approval")
    public ResponseEntity<ApiResponse<?>> getPendingApprovals() {
        ApiResponse<?> serviceResponse = deviceService.getPendingDeviceRequests();
        return ResponseEntity.ok(serviceResponse);
    }

    @GetMapping("/devices")
    @Operation(summary = "Get all devices", description = "Retrieves all registered devices in the system")
    public ResponseEntity<ApiResponse<?>> getDeviceStatus() {
        ApiResponse<?> serviceResponse = deviceService.getAllDevices();
        return ResponseEntity.ok(serviceResponse);
    }

    @GetMapping("/device/{userId}")
    @Operation(summary = "Get devices by user ID", description = "Retrieves all devices registered to a specific user")
    public ResponseEntity<ApiResponse<?>> getDeviceByUserId(@PathVariable Long userId) {
        ApiResponse<?> serviceResponse = deviceService.getDevicesByUserId(userId);
        return ResponseEntity.ok(serviceResponse);
    }

    @PatchMapping("/device/{deviceId}/{userId}/status")
    @Operation(summary = "Update device status", description = "Updates the status (active/inactive) of a specific device for a user")
    public ResponseEntity<ApiResponse<?>> updateDeviceStatus(@PathVariable String deviceId, @RequestParam DeviceStatus status, @PathVariable Long userId) {
        ApiResponse<?> serviceResponse = deviceService.updateDeviceStatus(deviceId, status, userId);
        return ResponseEntity.ok(serviceResponse);
    }

    @DeleteMapping("/devices/{deviceIds}")
    @Operation(summary = "Delete devices", description = "Deletes one or more devices by their IDs")
    public ResponseEntity<ApiResponse<?>> deleteDevices(@PathVariable List<String> deviceIds) {
        ApiResponse<?> serviceResponse = deviceService.deleteDevices(deviceIds);
        return ResponseEntity.ok(serviceResponse);
    }



}