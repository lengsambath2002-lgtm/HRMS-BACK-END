package com.kosign.bizweb_lms.device.service;

import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.device.dto.DeviceApprovalRequest;
import com.kosign.bizweb_lms.device.dto.DeviceRegistrationRequest;
import com.kosign.bizweb_lms.common.exception.BadRequestExceptionClass;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.device.model.DeviceSession;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import com.kosign.bizweb_lms.device.model.MultiDevice;
import com.kosign.bizweb_lms.device.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.auth.service.EmailService;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.HashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceService {
    private final DeviceManagementRepository deviceRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final EmailService emailService;
    private final CurrentCompany currentCompany;

    /**
     * Validate that all required device fields are properly set
     */
    private void validateDeviceFields(DeviceSession device) {
        if (device.getDeviceId() == null || device.getDeviceId().trim().isEmpty()) {
            throw new IllegalArgumentException("Device ID cannot be null or empty");
        }
        if (device.getUserId() == null) {
            throw new IllegalArgumentException("User ID cannot be null");
        }
        if (device.getUsername() == null || device.getUsername().trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be null or empty");
        }
        if (device.getStatus() == null) {
            throw new IllegalArgumentException("Device status cannot be null");
        }
    }

    /**
     * Register a new device for a user. If the user already has an active device,
     * the new device will be registered with PENDING status awaiting admin
     * approval.
     */
    @Transactional
    public ApiResponse<DeviceSession> registerDevice(DeviceRegistrationRequest request) {
        // The employee must be in the signed-in user's company.
        User user = currentCompany.ownUser(request.getUserId());
        String orgId = currentCompany.id();

        // Check if this device id is already registered for this user (may have duplicates - take first)
        List<DeviceSession> existingDevicesForUser = deviceRepository.findAllByDeviceIdAndUserId(
                request.getDeviceId(), request.getUserId());
        DeviceSession existingDeviceForUser = existingDevicesForUser.isEmpty() ? null : existingDevicesForUser.get(0);

        // If multiple rows exist for same device+user, keep one and remove duplicates
        if (existingDevicesForUser.size() > 1) {
            log.warn("Duplicate device sessions for deviceId={}, userId={}: {} rows. Keeping first, deleting others.",
                    request.getDeviceId(), request.getUserId(), existingDevicesForUser.size());
            for (int i = 1; i < existingDevicesForUser.size(); i++) {
                deviceRepository.delete(existingDevicesForUser.get(i));
            }
        }

        if (existingDeviceForUser != null) {
            log.info("Device {} already registered for user {} - Status: {}",
                    request.getDeviceId(), request.getUserId(), existingDeviceForUser.getStatus());

            // If device has null status, delete it and create a new one
            if (existingDeviceForUser.getStatus() == null) {
                log.info("Deleting device with null status: {}", existingDeviceForUser.getDeviceId());
                deviceRepository.delete(existingDeviceForUser);
                existingDeviceForUser = null; // Reset to null so we create a new device
            } else if (existingDeviceForUser.getStatus() == DeviceStatus.ACTIVE) {
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Device already registered and using.",
                        existingDeviceForUser,
                        LocalDateTime.now());
            } else if (existingDeviceForUser.getStatus() == DeviceStatus.PENDING) {
                // Keep existing pending request; show same simple pending message as first time
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Device registration pending admin approval. You already have an active device.",
                        existingDeviceForUser,
                        LocalDateTime.now());
            } else if (existingDeviceForUser.getStatus() == DeviceStatus.INACTIVE) {
                // Check if multi-device is enabled - if so, allow reactivation
                MultiDevice userMultiDevice = user.getMultiDevices();
                boolean isMultiDeviceEnabled = userMultiDevice == MultiDevice.ON;
                
                if (isMultiDeviceEnabled) {
                    log.info("Multi-device enabled - reactivating INACTIVE device for user {}", request.getUserId());
                    existingDeviceForUser.setStatus(DeviceStatus.ACTIVE);
                    deviceRepository.save(existingDeviceForUser);
                    
                    return new ApiResponse<>(
                            true,
                            HttpStatus.OK.value(),
                            "Device reactivated successfully. Multi-device is enabled.",
                            existingDeviceForUser,
                            LocalDateTime.now());
                } else {
                    throw new InternalServerErrorException("Device registration was rejected by admin. Please contact your admin for support");
                }
            }
        }
        
        // Check if this device id is registered for OTHER users (same company only: never touch another company's sessions)
        List<DeviceSession> devicesWithSameId = deviceRepository.findAllByDeviceIdAndOrganizationId(request.getDeviceId(), orgId);
        List<DeviceSession> devicesForOtherUsers = devicesWithSameId.stream()
                .filter(d -> !d.getUserId().equals(request.getUserId()))
                .toList();
        
        // Check if this is a new user (no existing devices) and device is active with another user
        List<DeviceSession> userDevicesCheck = deviceRepository.findAllByUserId(request.getUserId());
        boolean isNewUser = userDevicesCheck.isEmpty();
        boolean deviceActiveWithOtherUserForNewUser = false;
        if (isNewUser && !devicesForOtherUsers.isEmpty()) {
            deviceActiveWithOtherUserForNewUser = devicesForOtherUsers.stream()
                    .anyMatch(d -> d.getStatus() == DeviceStatus.ACTIVE);
            
            if (deviceActiveWithOtherUserForNewUser) {
                String otherUserIds = devicesForOtherUsers.stream()
                        .filter(d -> d.getStatus() == DeviceStatus.ACTIVE)
                        .map(d -> String.valueOf(d.getUserId()))
                        .collect(Collectors.joining(", "));
                
                log.info("New user {} attempting to register device {} which is already active with other user(s): {}. Setting status to PENDING.", 
                        request.getUserId(), request.getDeviceId(), otherUserIds);
            }
        }
        
        if (!devicesForOtherUsers.isEmpty()) {
            log.info("Device {} is registered for {} other user(s)", request.getDeviceId(), devicesForOtherUsers.size());
            
            // Check if any of the other users have active devices
            boolean hasActiveDeviceForOtherUser = devicesForOtherUsers.stream()
                    .anyMatch(d -> d.getStatus() == DeviceStatus.ACTIVE);
            
            if (hasActiveDeviceForOtherUser) {
                // If this is a new user, keep old user's device active and set new user to PENDING
                // Skip deactivation logic for new users
                if (!isNewUser) {
                    // Check multi-device setting for the requesting user (existing users only)
                    if (user.getMultiDevices() == MultiDevice.OFF) {
                        // Device is being used by another user and multi-device is OFF
                        // This could be a device transfer scenario (old user sold device to new user)
                        // Deactivate the old user's device and allow new user to register
                        log.info("Device is used by another user and requesting user has multi-device OFF - deactivating old user's device for transfer");
                        
                        // Delete active device sessions for other users (device transfer scenario)
                        for (DeviceSession device : devicesForOtherUsers) {
                            if (device.getStatus() == DeviceStatus.ACTIVE) {
                                log.info("Deleting device {} for old user {} (device transfer to new user {})", 
                                        device.getDeviceId(), device.getUserId(), request.getUserId());
                                deviceRepository.delete(device);
                            }
                        }
                    } else {
                        // Multi-device is ON - allow multiple users on same device
                        log.info("Multi-device enabled - allowing registration even though device is used by other users");
                    }
                } else {
                    // New user - keep old user's device active, new user will be set to PENDING
                    log.info("New user registering device active with another user - keeping old user's device active, new user will be PENDING");
                }
            }
            
            // Clean up INACTIVE devices for other users (old registrations)
            // Only clean up if not a new user scenario to preserve old user's active device
            if (!isNewUser || !deviceActiveWithOtherUserForNewUser) {
                for (DeviceSession device : devicesForOtherUsers) {
                    if (device.getStatus() == DeviceStatus.INACTIVE) {
                        log.info("Deleting INACTIVE device for other user: {}", device.getUserId());
                        deviceRepository.delete(device);
                    }
                }
            }
        }

        log.info("Processing mobile device registration for user {} with osType: {}, model: {}",
                request.getUserId(), request.getOsType(), request.getModel());

        // Check multi-device setting
        MultiDevice userMultiDevice = user.getMultiDevices();
        boolean isMultiDeviceEnabled = userMultiDevice == MultiDevice.ON;
        log.info("User {} multi-device setting: {} (value: {})", request.getUserId(), isMultiDeviceEnabled, userMultiDevice);
        
        // Check if the user already has an active device
        List<DeviceSession> userDevices = deviceRepository.findAllByUserId(request.getUserId());
        log.info("User {} has {} existing devices", request.getUserId(), userDevices.size());
        boolean hasActiveDevice = userDevices.stream()
                .anyMatch(device -> device.getStatus() == DeviceStatus.ACTIVE);
        log.info("User {} has active device: {}", request.getUserId(), hasActiveDevice);

        // Create a new device session
        DeviceSession newDevice = new DeviceSession();
        newDevice.setDeviceId(request.getDeviceId());
        newDevice.setUserId(request.getUserId());
        newDevice.setUsername(user.getName());
        newDevice.setOsType(request.getOsType());
        newDevice.setModel(request.getModel());
        newDevice.setOsVersion(request.getOsVersion());
        newDevice.setCreatedAt(LocalDateTime.now());
        newDevice.setInternalId(user.getInternalId());

        log.info("Setting device fields - username: '{}' for user {}",
                newDevice.getUsername(), request.getUserId());

        // Check if device is being used by another user (after potential deactivation above)
        boolean deviceUsedByOtherUser = !devicesForOtherUsers.isEmpty() && 
                devicesForOtherUsers.stream().anyMatch(d -> d.getStatus() == DeviceStatus.ACTIVE);
        
        // Set status based on multi-device setting, existing devices, and other users
        log.info("Setting device status - hasActiveDevice: {}, isMultiDeviceEnabled: {}, deviceUsedByOtherUser: {}", 
                hasActiveDevice, isMultiDeviceEnabled, deviceUsedByOtherUser);
        
        if (hasActiveDevice) {
            if (isMultiDeviceEnabled) {
                // Multi-device ON: Set new device to ACTIVE and activate all existing devices
                log.info("Multi-device enabled with existing devices - setting new device to ACTIVE");
                newDevice.setStatus(DeviceStatus.ACTIVE);
                
                // Activate all existing devices for this user
                for (DeviceSession device : userDevices) {
                    if (device.getStatus() == DeviceStatus.PENDING || device.getStatus() == DeviceStatus.INACTIVE) {
                        log.info("Activating existing device {} from status {}", device.getDeviceId(), device.getStatus());
                        device.setStatus(DeviceStatus.ACTIVE);
                        deviceRepository.save(device);
                    }
                }
                
                // If this device is active with another user, delete that user's session (device transfer)
                if (!devicesForOtherUsers.isEmpty()) {
                    for (DeviceSession otherUserDevice : devicesForOtherUsers) {
                        if (otherUserDevice.getStatus() == DeviceStatus.ACTIVE) {
                            log.info("Device {} is active with another user {}. Deleting session for that user.", 
                                    otherUserDevice.getDeviceId(), otherUserDevice.getUserId());
                            deviceRepository.delete(otherUserDevice);
                        }
                    }
                }
            } else {
                // Multi-device OFF: Set new device to PENDING (old behavior - requires admin approval)
                log.info("Multi-device disabled with existing devices - setting new device to PENDING");
                newDevice.setStatus(DeviceStatus.PENDING);
                
                // If this device is active with another user, delete that user's session
                if (!devicesForOtherUsers.isEmpty()) {
                    for (DeviceSession otherUserDevice : devicesForOtherUsers) {
                        if (otherUserDevice.getStatus() == DeviceStatus.ACTIVE) {
                            log.info("Device {} is active with another user {}. Deleting session for that user.", 
                                    otherUserDevice.getDeviceId(), otherUserDevice.getUserId());
                            deviceRepository.delete(otherUserDevice);
                        }
                    }
                }
            }
        } else {
            // If this is the user's first device
            if (deviceActiveWithOtherUserForNewUser) {
                // New user trying to register device active with another user - set to PENDING
                log.info("First device for new user but device is active with another user - setting to PENDING");
                newDevice.setStatus(DeviceStatus.PENDING);
                
                // Delete the device session for the previous user (device transfer)
                if (!devicesForOtherUsers.isEmpty()) {
                    for (DeviceSession otherUserDevice : devicesForOtherUsers) {
                        if (otherUserDevice.getStatus() == DeviceStatus.ACTIVE) {
                            log.info("Device {} is active with another user {}. Deleting session for that user.", 
                                    otherUserDevice.getDeviceId(), otherUserDevice.getUserId());
                            deviceRepository.delete(otherUserDevice);
                        }
                    }
                }
            } else {
                // First device and not active with another user - auto-approve and activate it
                log.info("First device for user - setting to ACTIVE");
                newDevice.setStatus(DeviceStatus.ACTIVE);
                
                // If this device is active with another user, delete that user's session
                if (!devicesForOtherUsers.isEmpty()) {
                    for (DeviceSession otherUserDevice : devicesForOtherUsers) {
                        if (otherUserDevice.getStatus() == DeviceStatus.ACTIVE) {
                            log.info("Device {} is active with another user {}. Deleting session for that user.", 
                                    otherUserDevice.getDeviceId(), otherUserDevice.getUserId());
                            deviceRepository.delete(otherUserDevice);
                        }
                    }
                }
            }
        }
        
        log.info("Final device status set to: {}", newDevice.getStatus());

        // If this is a new PENDING request, notify HR admins by email (Thymeleaf HTML)
        if (newDevice.getStatus() == DeviceStatus.PENDING) {
            try {
                List<User> hrAdmins = userRepository.findAllByRolesAndOrganization_Id(Role.HR_ADMIN, orgId);
                String subject = "[CO-HR] New mobile device pending approval";
                Map<String, Object> model = new HashMap<>();
                model.put("userFullName", user.getFullName());
                model.put("userId", user.getId());
                model.put("deviceId", newDevice.getDeviceId());
                model.put("osType", newDevice.getOsType() != null ? newDevice.getOsType() : "");
                model.put("osVersion", newDevice.getOsVersion() != null ? newDevice.getOsVersion() : "");
                model.put("model", newDevice.getModel() != null ? newDevice.getModel() : "");
                model.put("createdAt", newDevice.getCreatedAt() != null
                        ? newDevice.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) : "");

                if (hrAdmins == null || hrAdmins.isEmpty()) {
                    log.warn("No HR admin to notify about a device request.");
                } else {
                    for (User hr : hrAdmins) {
                        if (hr.getEmail() != null && !hr.getEmail().isBlank()) {
                            emailService.sendHtmlEmail(hr.getEmail(), subject, "email/device-request-to-hr", model);
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to send HR notification email for pending device: {}", e.getMessage());
            }
        }

        // Validate required fields after status is set
        validateDeviceFields(newDevice);

        // Save the device
        deviceRepository.save(newDevice);

        // Return appropriate message based on status
        if (hasActiveDevice) {
            if (isMultiDeviceEnabled) {
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Device registered and activated successfully. Multi-device is enabled, so all your devices are now using.",
                        newDevice,
                        LocalDateTime.now());
            } else {
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Device registration pending admin approval. You already have an active device.",
                        newDevice,
                        LocalDateTime.now());
            }
        } else {
            if (newDevice.getStatus() == DeviceStatus.PENDING) {
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Device registration pending admin approval. This device is currently active with another user.",
                        newDevice,
                        LocalDateTime.now());
            } else {
                return new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Mobile device registered and used successfully.",
                        newDevice,
                        LocalDateTime.now());
            }
        }
    }

    /** Number of devices of the signed-in admin's company waiting for approval. */
    @Transactional(readOnly = true)
    public long countPendingDeviceRequests() {
        return deviceRepository.countByStatusAndOrganizationId(DeviceStatus.PENDING, currentCompany.id());
    }

    public ApiResponse<List<DeviceSession>> getPendingDeviceRequests() {
        List<DeviceSession> pendingDevices = deviceRepository.findAllByStatusAndOrganizationId(DeviceStatus.PENDING, currentCompany.id());
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Pending device requests retrieved successfully.",
                pendingDevices,
                LocalDateTime.now());
    }

    @Transactional
    public ApiResponse<DeviceSession> processDeviceApproval(DeviceApprovalRequest request) {
        // The employee must be in the signed-in admin's company.
        currentCompany.ownUser(request.getUserId());
        String orgId = currentCompany.id();
        // Find device by deviceId - handle multiple results
        List<DeviceSession> devices = deviceRepository.findAllByDeviceIdAndOrganizationId(request.getDeviceId(), orgId);
        DeviceSession deviceSession = devices.stream()
                .filter(d -> d.getUserId().equals(request.getUserId()))
                .findFirst()
                .orElse(null);

        if (deviceSession == null) {
            throw new NotFoundExceptionClass("Device session not found with ID: " + request.getDeviceId() + " for user: " + request.getUserId());
        }

        if (deviceSession.getStatus() != DeviceStatus.PENDING) {
            throw new BadRequestExceptionClass("Device is not in PENDING status. Current status: " + deviceSession.getStatus());
        }

        if (request.isApproved()) {
            User deviceUser = userRepository.findUserById(request.getUserId());
            if (deviceUser == null) {
                throw new NotFoundExceptionClass("User not found with ID: " + request.getUserId());
            }

            boolean isMultiDeviceEnabled = deviceUser.getMultiDevices() == MultiDevice.ON;

            // If approved, set current device to ACTIVE
            deviceSession.setStatus(DeviceStatus.ACTIVE);
            
            // Find all devices with the same deviceId that belong to OTHER users; delete their sessions (device transfer)
            List<DeviceSession> devicesWithSameId = deviceRepository.findAllByDeviceIdAndOrganizationId(request.getDeviceId(), orgId);
            List<DeviceSession> devicesForOtherUsers = devicesWithSameId.stream()
                    .filter(d -> !d.getUserId().equals(request.getUserId()))
                    .toList();
            for (DeviceSession otherUserDevice : devicesForOtherUsers) {
                if (otherUserDevice.getStatus() == DeviceStatus.ACTIVE) {
                    log.info("Deleting device {} for old user {} (device approved for new user {})",
                            otherUserDevice.getDeviceId(), otherUserDevice.getUserId(), request.getUserId());
                    deviceRepository.delete(otherUserDevice);
                }
            }
            
            deviceRepository.save(deviceSession);

            try {
                if (!isMultiDeviceEnabled) {
                    // MultiDevice OFF: keep only one device for the user (the approved device)
                    deviceRepository.deleteAllByUserIdAndIdNot(request.getUserId(), deviceSession.getId());
                    log.info("Device approved (multi-device OFF): kept approved device, removed other devices for user {}", request.getUserId());
                } else {
                    // MultiDevice ON:
                    // - Keep current user's devices (ACTIVE + PENDING)
                    // - Ensure the latest createdAt device is ACTIVE ("last access active")
                    // - Delete INACTIVE (and NULL) sessions to keep DB clean
                    List<DeviceSession> userDevicesAfter = deviceRepository.findAllByUserId(request.getUserId());
                    DeviceSession latest = userDevicesAfter.stream()
                            .max(Comparator.comparing(DeviceSession::getCreatedAt,
                                    Comparator.nullsLast(Comparator.naturalOrder())))
                            .orElse(null);
                    if (latest != null && latest.getStatus() != DeviceStatus.ACTIVE) {
                        latest.setStatus(DeviceStatus.ACTIVE);
                        deviceRepository.save(latest);
                    }
                    deviceRepository.deleteAllByUserIdAndStatusOrNull(request.getUserId(), DeviceStatus.INACTIVE);
                }
            } catch (Exception e) {
                log.warn("Failed to cleanup device sessions after approval: {}", e.getMessage());
            }

            // Send HTML email back to user informing approval (Thymeleaf)
            try {
                if (deviceUser != null) {
                    String to = (deviceUser.getEmail() != null && !deviceUser.getEmail().isBlank())
                            ? deviceUser.getEmail()
                            : null;
                    String subject = "[CO-HR] Your mobile device has been approved";
                    Map<String, Object> model = new HashMap<>();
                    model.put("userFullName", deviceUser.getFullName());
                    model.put("deviceId", deviceSession.getDeviceId());
                    model.put("osType", deviceSession.getOsType() != null ? deviceSession.getOsType() : "");
                    model.put("osVersion", deviceSession.getOsVersion() != null ? deviceSession.getOsVersion() : "");
                    model.put("model", deviceSession.getModel() != null ? deviceSession.getModel() : "");
                    model.put("status", deviceSession.getStatus() != null ? deviceSession.getStatus().name() : "ACTIVE");
                    emailService.sendHtmlEmail(to, subject, "email/device-approved-to-user", model);
                }
            } catch (Exception e) {
                log.warn("Failed to send approval email to user: {}", e.getMessage());
            }
            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Mobile device approved successfully.",
                    deviceSession,
                    LocalDateTime.now());
        } else {
            // If rejected, delete the device session (do not store INACTIVE)
            DeviceSession rejected = deviceSession;
            deviceRepository.delete(deviceSession);
            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Device registration rejected.",
                    rejected,
                    LocalDateTime.now());
        }
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<Map<String, Object>>> getAllDevices() {
        List<Map<String, Object>> deviceDtos = deviceRepository.findAllByOrganizationId(currentCompany.id()).stream()
                // ✅ Sort with custom logic: PENDING first, then by internalId DESC, then
                // createdAt DESC
                .sorted(Comparator
                        .comparing((DeviceSession d) -> d.getStatus() == DeviceStatus.PENDING, 
                                Comparator.reverseOrder()) // pending first
                        .thenComparing(DeviceSession::getInternalId,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(DeviceSession::getCreatedAt,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .map(device -> {
                    Map<String, Object> dto = new HashMap<>();
                    dto.put("id", device.getId());
                    dto.put("deviceId", device.getDeviceId());
                    dto.put("userId", device.getUserId());
                    dto.put("internalId", device.getInternalId());
                    dto.put("username", device.getUsername());
                    dto.put("osType", device.getOsType());
                    dto.put("model", device.getModel());
                    dto.put("osVersion", device.getOsVersion());
                    dto.put("status", device.getStatus().name());
                    dto.put("createdAt", device.getCreatedAt());
                    return dto;
                })
                .collect(Collectors.toList());

        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Devices retrieved successfully (pending first).",
                deviceDtos,
                LocalDateTime.now());
    }

    // get device by user id
    @Transactional(readOnly = true)
    public ApiResponse<List<Map<String, Object>>> getDevicesByUserId(Long userId) {
        currentCompany.ownUser(userId);
        List<DeviceSession> devices = deviceRepository.findAllByUserId(userId);

        // Create DTOs to avoid potential serialization issues
        List<Map<String, Object>> deviceDtos = devices.stream()
                .map(device -> {
                    Map<String, Object> dto = new HashMap<>();
                    dto.put("id", device.getId());
                    dto.put("deviceId", device.getDeviceId());
                    dto.put("userId", device.getUserId());
                    dto.put("internalId", device.getInternalId());
                    dto.put("username", device.getUsername());
                    dto.put("osType", device.getOsType());
                    dto.put("model", device.getModel());
                    dto.put("osVersion", device.getOsVersion());
                    dto.put("status", device.getStatus().name());
                    dto.put("createdAt", device.getCreatedAt());
                    return dto;
                }).collect(Collectors.toList());
        
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Devices for user ID " + userId + " retrieved successfully.",
                deviceDtos,
                LocalDateTime.now());
    }

    @Transactional
    public ApiResponse<DeviceSession> updateDeviceStatus(String deviceId, DeviceStatus status, Long userId) {
        // The employee must be in the signed-in admin's company.
        currentCompany.ownUser(userId);
        // Handle multiple devices with same deviceId
        List<DeviceSession> devices = deviceRepository.findAllByDeviceIdAndOrganizationId(deviceId, currentCompany.id());
        DeviceSession device = devices.stream()
                .filter(d -> d.getUserId().equals(userId))
                .findFirst()
                .orElse(null);
        
        if (device == null) {
            throw new NotFoundExceptionClass("Device not found with Device Id: " + deviceId + " for user: " + userId);
        }

        // First update the status of the specified device
        device.setStatus(status);
        deviceRepository.save(device);

        // If this device is being set to ACTIVE, delete all other device sessions for this user (do not store INACTIVE)
        if (status == DeviceStatus.ACTIVE) {
            List<DeviceSession> userDevices = deviceRepository.findAllByUserId(userId);
            for (DeviceSession otherDevice : userDevices) {
                if (!otherDevice.getDeviceId().equals(deviceId) && otherDevice.getStatus() == DeviceStatus.ACTIVE) {
                    deviceRepository.delete(otherDevice);
                }
            }
            
            // Update user's available checking to "N" when device is activated
            try {
                userService.updateAvailableChecking(userId, "N");
                log.info("Set available checking to 'N' for user {} when device {} was activated", userId, deviceId);
            } catch (Exception e) {
                log.error("Failed to update available checking for user {}: {}", userId, e.getMessage());
                throw new InternalServerErrorException("Failed to update available checking: " + e.getMessage());
            }
        }
        
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Device status updated successfully.",
                device,
                LocalDateTime.now());
    }

    @Transactional
    public ApiResponse<Void> deleteDevices(List<String> deviceId) {
        User user = userService.getLoggedInUser();
        if (!user.getRoles().contains(Role.HR_ADMIN)) {
            throw new com.kosign.bizweb_lms.common.exception.ForbiddenException("Access denied. Only HR_ADMIN can delete devices.");
        }
        
        // Only sessions of employees of the admin's own company.
        deviceRepository.deleteAllByDeviceIdInAndOrganizationId(deviceId, currentCompany.id());
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Devices deleted successfully.",
                null,
                LocalDateTime.now());
    }

}