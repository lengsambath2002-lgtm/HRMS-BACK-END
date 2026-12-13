package com.kosign.bizweb_lms.notification.service;

import com.kosign.bizweb_lms.leave.service.LeaveQueryService;

import com.kosign.bizweb_lms.device.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.leave.repository.LeaveRepository;
import com.kosign.bizweb_lms.notification.dto.NotificationListResponseDto;
import com.kosign.bizweb_lms.notification.dto.NotificationReceiverResponseDto;
import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.notification.dto.NotificationResponseDto;
import com.kosign.bizweb_lms.notification.dto.RegisterDeviceTokenReq;
import com.kosign.bizweb_lms.notification.dto.WebPushNotificationRequest;
import com.kosign.bizweb_lms.notification.dto.WebPushSubscriptionRequest;
import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import com.kosign.bizweb_lms.notification.repository.NotificationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationReceiverRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationRepository;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.overtime.repository.OverTimeRequestRepository;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;

import com.kosign.bizweb_lms.notification.model.WebPushSubscription;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.device.service.DeviceService;
import com.kosign.bizweb_lms.notification.service.WebPushService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import jakarta.transaction.Transactional;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.stream.Collectors;;

@Service
public class NotificationService {
    private final Logger logger = Logger.getLogger(NotificationService.class.getName());
    private final UserService userService;
    private final NotificationRepository notificationRepository;
    private final UserNotificationRepository userNotificationRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;
    private final DepartmentRepository departmentRepository;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final FirebaseMessaging fcm;
    private final LeaveQueryService leaveQueryService;
    private final LeaveRepository leaveRepository;
    private final DeviceManagementRepository deviceManagementRepository;
    private final DeviceService deviceService;
    private final WebPushService webPushService;
    private final CurrentCompany currentCompany;

    public NotificationService(UserService userService, NotificationRepository notificationRepository, UserNotificationRepository userNotificationRepository, UserNotificationReceiverRepository userNotificationReceiverRepository, DepartmentRepository departmentRepository, OverTimeRequestRepository overTimeRequestRepository, FirebaseMessaging fcm, @Lazy LeaveQueryService leaveQueryService, DeviceManagementRepository deviceManagementRepository, DeviceService deviceService, WebPushService webPushService, LeaveRepository leaveRepository, CurrentCompany currentCompany) {
        this.userService = userService;
        this.notificationRepository = notificationRepository;
        this.userNotificationRepository = userNotificationRepository;
        this.userNotificationReceiverRepository = userNotificationReceiverRepository;
        this.departmentRepository               = departmentRepository;
        this.overTimeRequestRepository          = overTimeRequestRepository;
        this.leaveRepository = leaveRepository;
        this.fcm                                = fcm;
        this.leaveQueryService                  = leaveQueryService;
        this.deviceManagementRepository = deviceManagementRepository;
        this.deviceService = deviceService;
        this.webPushService = webPushService;
        this.currentCompany = currentCompany;
    }

    /**
     * Check Firebase connection and configuration status
     */
    public Map<String, Object> checkFirebaseStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        try {
            // Check if FirebaseApp is initialized
            if (FirebaseApp.getApps().isEmpty()) {
                status.put("status", "error");
                status.put("message", "FirebaseApp not initialized");
                return status;
            }

            FirebaseApp app = FirebaseApp.getInstance();
            status.put("status", "connected");
            status.put("projectId", app.getOptions().getProjectId());
            status.put("appName", app.getName());
            status.put("message", "Firebase is properly configured");
            
            // Try to get FirebaseMessaging instance
            try {
                FirebaseMessaging messaging = FirebaseMessaging.getInstance(app);
                status.put("messagingAvailable", true);
                status.put("messagingService", "FirebaseMessaging instance created successfully");
            } catch (Exception e) {
                status.put("messagingAvailable", false);
                status.put("messagingError", e.getMessage());
            }
            
        } catch (Exception e) {
            status.put("status", "error");
            status.put("message", "Error checking Firebase status: " + e.getMessage());
            status.put("error", e.getClass().getSimpleName());
        }
        return status;
    }

    public ApiResponse<?> registerDeviceToken(RegisterDeviceTokenReq request) {
        // Validate request
        if (request.getDeviceToken() == null || request.getDeviceToken().isBlank()) {
            throw new IllegalArgumentException("Device token cannot be null or empty");
        }
        if (request.getUserId() == null) {
            throw new IllegalArgumentException("User ID cannot be null");
        }
        // The employee must be in the signed-in user's company.
        currentCompany.ownUser(request.getUserId());

        // Check if user already has a registered token (regardless of the token value)
        List<NotificationModel> existingUserTokens =
                notificationRepository.findByUserId(request.getUserId());

        NotificationModel savedToken;
        boolean isUpdate = false;

        if (!existingUserTokens.isEmpty()) {
            // Update the existing token with new information (user is re-registering with new token)
            // Get the first token (or most recent one) for this user
            NotificationModel token = existingUserTokens.get(0);
            token.setDeviceToken(request.getDeviceToken());
            token.setModel(request.getModel());
            token.setOsType(request.getOsType());
            token.setOsVersion(request.getOsVersion());
            savedToken = notificationRepository.save(token);
            isUpdate = true;
            logger.info("Updated device token for user ID: " + request.getUserId());
        } else {
            // Create a new FCM token registration
            NotificationModel newToken = new NotificationModel();
            newToken.setUserId(request.getUserId());
            newToken.setDeviceToken(request.getDeviceToken());
            newToken.setModel(request.getModel());
            newToken.setOsType(request.getOsType());
            newToken.setOsVersion(request.getOsVersion());
            savedToken = notificationRepository.save(newToken);
            logger.info("Registered new device token for user ID: " + request.getUserId());
        }

        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                isUpdate ? "Device token updated successfully." : "Device token registered successfully.",
                savedToken,
                LocalDateTime.now()
        );
    }

    /**
     * Push requested over HTTP: only FCM tokens registered by employees of the signed-in user's company
     * are used; other tokens are dropped. Internal callers (leave/overtime) use {@link #pushNotification}.
     */
    public ApiResponse<?> pushNotificationFromRequest(NotificationRequest request) {
        if (request != null && request.getToken() != null && !request.getToken().isEmpty()) {
            List<String> requested = request.getToken().stream()
                    .filter(token -> token != null && !token.trim().isEmpty() && !token.equals("string"))
                    .distinct()
                    .toList();
            java.util.Set<String> own = requested.isEmpty() ? java.util.Set.of()
                    : notificationRepository.findByDeviceTokenInAndOrganizationId(requested, currentCompany.id()).stream()
                        .map(NotificationModel::getDeviceToken)
                        .collect(Collectors.toSet());
            request.setToken(requested.stream().filter(own::contains).collect(Collectors.toList()));
        }
        return pushNotification(request);
    }

    public ApiResponse<?> pushNotification(NotificationRequest request) {
        // Validate request
        if (request == null || request.getToken() == null || request.getToken().isEmpty()) {
            throw new IllegalArgumentException("Token list cannot be null or empty");
        }

        // Filter out invalid tokens (null, empty, or placeholder "string")
        List<String> validTokens = request.getToken().stream()
                .filter(token -> token != null && !token.trim().isEmpty() && !token.equals("string"))
                .toList();

        if (validTokens.isEmpty()) {
            throw new IllegalArgumentException("No valid FCM tokens provided. Tokens must be non-empty and not placeholder values.");
        }

        // Build notification
        Notification.Builder notificationBuilder = Notification.builder()
                .setTitle(request.getTitle() != null && !request.getTitle().isBlank() ? request.getTitle() : "CO-HR")
                .setBody(request.getBody());
        
        // Add image only if provided and not empty
        if (request.getImage() != null && !request.getImage().isBlank()) {
            notificationBuilder.setImage(request.getImage());
        }
        
        Notification notification = notificationBuilder.build();

        ApnsConfig apnsConfig = ApnsConfig.builder()
                .setAps(Aps.builder()
                        .setSound("default")
                        .build())
                .build();

        AndroidNotification androidNotification = AndroidNotification.builder()
                .setSound("default")
                .build();

        AndroidConfig androidConfig = AndroidConfig.builder()
                .setNotification(androidNotification)
                .build();

        MulticastMessage message = MulticastMessage.builder()
                .addAllTokens(validTokens)
                .setNotification(notification)
                .setApnsConfig(apnsConfig)
                .setAndroidConfig(androidConfig)
                .build();

        BatchResponse result;
        try {
            result = fcm.sendEachForMulticast(message);
        } catch (FirebaseMessagingException e) {
            // Extract user-friendly error message
            String errorMessage = "Failed to send notification: " + extractErrorMessage(e);
            throw new InternalServerErrorException(errorMessage);
        }

        // Process results and create a clean response
        int successCount = result.getSuccessCount();
        int failureCount = result.getFailureCount();
        List<SendResponse> responses = result.getResponses();

        // Build a clean response summary
        List<Map<String, Object>> responseSummary = new ArrayList<>();
        List<String> invalidTokens = new ArrayList<>();
        List<String> failedTokens = new ArrayList<>();

        for (int i = 0; i < responses.size(); i++) {
            SendResponse response = responses.get(i);
            String token = validTokens.get(i);
            Map<String, Object> tokenResult = new LinkedHashMap<>();

            if (response.isSuccessful()) {
                tokenResult.put("token", maskToken(token));
                tokenResult.put("status", "success");
                tokenResult.put("messageId", response.getMessageId());
            } else {
                tokenResult.put("token", maskToken(token));
                tokenResult.put("status", "failed");
                Exception exception = response.getException();
                if (exception != null) {
                    String errorMsg = extractErrorMessage(exception);
                    tokenResult.put("error", errorMsg);

                    // Check if it's an invalid token error
                    if (errorMsg.contains("not a valid FCM registration token") ||
                        errorMsg.contains("INVALID_ARGUMENT")) {
                        invalidTokens.add(maskToken(token));
                    } else {
                        failedTokens.add(maskToken(token));
                    }
                }
            }
            responseSummary.add(tokenResult);
        }

        // Build response message
        String responseMessage;
        if (failureCount == 0) {
            responseMessage = "Notification sent successfully to " + successCount + " device(s).";
        } else if (successCount == 0) {
            responseMessage = "Failed to send notification to all devices. " +
                     (invalidTokens.isEmpty() ? "" : invalidTokens.size() + " invalid token(s).");
        } else {
            responseMessage = "Notification sent to " + successCount + " device(s). " +
                     failureCount + " device(s) failed. " +
                     (invalidTokens.isEmpty() ? "" : invalidTokens.size() + " invalid token(s).");
        }

        // Create clean response payload
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("successCount", successCount);
        payload.put("failureCount", failureCount);
        payload.put("totalTokens", validTokens.size());
        payload.put("responses", responseSummary);
        if (!invalidTokens.isEmpty()) {
            payload.put("invalidTokens", invalidTokens);
        }
        if (!failedTokens.isEmpty()) {
            payload.put("failedTokens", failedTokens);
        }

        return new ApiResponse<>(
                successCount > 0,
                HttpStatus.OK.value(),
                responseMessage,
                payload,
                LocalDateTime.now()
        );
    }

    /**
     * Extract user-friendly error message from exception
     */
    private String extractErrorMessage(Exception e) {
        if (e == null) {
            return "Unknown error";
        }

        String message = e.getMessage();
        if (message == null || message.isEmpty()) {
            return e.getClass().getSimpleName();
        }

        // Extract Firebase error message if present
        if (message.contains("error")) {
            try {
                // Try to extract the Firebase error message from JSON-like string
                int errorIndex = message.indexOf("\"message\":");
                if (errorIndex > 0) {
                    int start = message.indexOf("\"", errorIndex + 10) + 1;
                    int end = message.indexOf("\"", start);
                    if (end > start) {
                        return message.substring(start, end);
                    }
                }
            } catch (Exception ignored) {
                // Fall through to return original message
            }
        }

        // Return simplified error message
        if (message.contains("not a valid FCM registration token")) {
            return "Invalid FCM registration token";
        } else if (message.contains("INVALID_ARGUMENT")) {
            return "Invalid argument provided";
        } else if (message.length() > 200) {
            // Truncate very long messages
            return message.substring(0, 200) + "...";
        }

        return message;
    }

    /**
     * Mask token for security (show only first and last few characters)
     */
    private String maskToken(String token) {
        if (token == null || token.length() <= 10) {
            return "***";
        }
        return token.substring(0, 6) + "..." + token.substring(token.length() - 4);
    }

    // get all user notification by current user
    public ApiResponse<List<UserNotification>> getAllNotifications() {
        Long userId = userService.getLoggedInUser().getId();
        System.out.println("Logged in User ID: " + userId);

        // Fetch notifications for the logged-in user
        List<UserNotification> notifications = userNotificationRepository.getAllNotificationsByReceiverId(userId);
        if (notifications == null || notifications.isEmpty()) {
            System.out.println("No notifications found for the sender ID: " + userId);
            return new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "No notifications found",
                    new ArrayList<>(),
                    LocalDateTime.now()
            );
        }

        System.out.println("Total notifications retrieved: " + notifications.size());

        for (UserNotification notification : notifications) {
            List<UserNotificationReceiver> userNotificationReceiver = userNotificationReceiverRepository.getAllByNotificationId(notification.getNotificationId());

            // Set isRead from UserNotificationReceiver for the logged-in user
            UserNotificationReceiver receiverForUser = userNotificationReceiver.stream()
                    .filter(receiver -> receiver.getReceiver().getId().equals(userId))
                    .findFirst()
                    .orElse(null);
            if (receiverForUser != null) {
                notification.setIsRead(receiverForUser.getIsRead());
            }

            if (userNotificationReceiver.size() == 1) {
                for (UserNotificationReceiver receiver : userNotificationReceiver) {
                    notification.setStatus(receiver.getStatus());
                }
            }

            if (userNotificationReceiver.size() > 1) {
                boolean allSameStatus = true; // Flag to check if all statuses are the same
                LeaveStatus firstStatus = LeaveStatus.valueOf(userNotificationReceiver.get(0).getStatus());

                for (int i = 1; i < userNotificationReceiver.size(); i++) {
                    UserNotificationReceiver receiver = userNotificationReceiver.get(i);

                    // Compare the current receiver's status with the first receiver's status
                    if (!receiver.getStatus().equals(firstStatus)) {
                        allSameStatus = false; // Found a different status
                        break; // No need to check further, we can exit the loop
                    }
                }

                // Determine the overall notification status based on comparison
                if (allSameStatus) {
                    // All statuses are the same
                    notification.setStatus(firstStatus.toString()); // Set to the common status
                } else {
                    // Statuses are mixed
                    notification.setStatus("PENDING");
                }
            }
        }
        // Return the result based on the final list content
        return new ApiResponse<>(true,
                HttpStatus.OK.value(),
                "success",
                notifications,
                LocalDateTime.now()
        );
    }

    public ApiResponse<?> getNotificationsByDepartment(int page, int size, String sortDirection) {
        Long userId = userService.getLoggedInUser().getId();
        System.out.println("Logged in User ID: " + userId);

        User loggedInUser = userService.getLoggedInUser();
        Department userDepartment = loggedInUser.getDepartment();
        String departmentName = userDepartment.getName();
        // Department names repeat across companies: only notifications sent within the user's own company.
        String orgId = loggedInUser.getOrganization() != null ? loggedInUser.getOrganization().getId() : null;

        List<UserNotification> notifications;

        // Check if the logged-in user's department is "iOS" or "Android"
        if ("iOS".equalsIgnoreCase(departmentName) || "Android".equalsIgnoreCase(departmentName)) {
            System.out.println("User belongs to 'iOS' or 'Android'. Retrieving notifications for both departments.");

            // Fetch 'Leave' notifications for departments "iOS" and "Android", excluding the user's own notifications
            notifications = userNotificationRepository.getLeaveNotificationsByDepartmentsExcludingUserAndStatusInOrganization(List.of("iOS", "Android"), userId, orgId);
        } else {
            System.out.println("User belongs to department: " + departmentName + ". Retrieving notifications for this department only.");

            // Fetch 'Leave' notifications for the user's department, excluding the user's own notifications
            notifications = userNotificationRepository.getLeaveNotificationsByDepartmentExcludingUserAndStatusInOrganization(departmentName, userId, orgId);
        }

        if (notifications == null || notifications.isEmpty()) {
            System.out.println("No notifications found for the department(s).");
            return new ApiResponse<>(false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(), "No 'Leave' notifications found for the department(s)", new ArrayList<>(), LocalDateTime.now());
        }

        System.out.println("Total notifications retrieved: " + notifications.size());

        // Filter out overtime requests based on requestId
        notifications = notifications.stream()
                .filter(notification -> notification.getTitle() == null || !notification.getTitle().equals("Your Overtime"))
                .filter(notification -> notification.getTitle() == null || !isRequestIdExist(notification.getRequestId()) && !isOvertimeRequest(notification.getRequestId()))
                .filter(notification -> {
                    try{
                        Long senderId = leaveQueryService.getLeaveById(notification.getRequestId()).getUser().getId();
                        return (notification.getSender().getId().equals(senderId));
                    }catch (Exception e){
                        System.out.println("Leave not fount for requestId : "+notification.getRequestId());
                        return false;
                    }
//                    Long userid = leaveQueryService.getLeaveById(notification.getRequ estId()).getUser().getId();
//                    return !(notification.getSender().getId() == userid);
                })
                .sorted(Comparator.comparing(UserNotification::getCreatedDate).reversed())
                .collect(Collectors.toList());

        // Set isRead from UserNotificationReceiver for the logged-in user and map to DTO
        List<NotificationResponseDto> allDtos = new ArrayList<>();
        for (UserNotification notification : notifications) {
            List<UserNotificationReceiver> receivers = userNotificationReceiverRepository.getAllByNotificationId_AndReceiver(
                    notification.getNotificationId(), userId);
            Boolean isRead = false;
            if (!receivers.isEmpty()) {
                // Get the first receiver (should be only one for this user and notification)
                isRead = receivers.get(0).getIsRead();
            }
            
            // Map to DTO
            allDtos.add(mapNotificationToDto(notification, isRead));
        }

        // Apply pagination
        int totalElements = allDtos.size();
        int start = page * size;
        int end = Math.min(start + size, totalElements);
        
        List<NotificationResponseDto> pagedDtos;
        if (start >= totalElements) {
            pagedDtos = new ArrayList<>();
        } else {
            pagedDtos = allDtos.subList(start, end);
        }

        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "success",
                pagedDtos,
                LocalDateTime.now()
        );
    }
    
    private NotificationResponseDto mapNotificationToDto(UserNotification notification, Boolean isRead) {
        User sender = notification.getSender();
        
        NotificationResponseDto.SimpleUserDto senderDto = NotificationResponseDto.SimpleUserDto.builder()
                .id(sender.getId())
                .name(sender.getName())
                .fullName(sender.getFullName())
                .profilePhoto(sender.getProfilePhoto())
                .email(sender.getEmail())
                .position(sender.getPosition())
                .build();
        
        return NotificationResponseDto.builder()
                .notificationId(notification.getNotificationId())
                .title(notification.getTitle())
                .content(notification.getContent())
                .type(notification.getType())
                .status(notification.getStatus())
                .createdDate(notification.getCreatedDate())
                .requestId(notification.getRequestId())
                .sender(senderDto)
                .duration(notification.getDuration())
                .startDate(notification.getStartDate())
                .endDate(notification.getEndDate())
                .isRead(isRead)
                .build();
    }

    /** Only a notification sent by an employee of the signed-in user's company (otherwise null, as "not found"). */
    public UserNotification getNotificationById(Long notificationId) {
        return userNotificationRepository.findById(notificationId)
                .filter(n -> currentCompany.owns(n.getSender()))
                .orElse(null);
    }

    // saved notification
    public UserNotification savedUserNotification(UserNotification userNotification) {
        return userNotificationRepository.save(userNotification);

    }

    @Transactional
    public ApiResponse<?> markAllNotificationRead() {
        Long userId = userService.getLoggedInUser().getId();
        
        // Get ALL notifications for the user (without status/type filters)
        List<UserNotificationReceiver> notifications = userNotificationReceiverRepository.findByReceiver_Id(userId);
        
        logger.info("Found " + (notifications != null ? notifications.size() : 0) + " notifications for user ID: " + userId);
        
        // Handle empty list case
        if (notifications == null || notifications.isEmpty()) {
            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "No notifications found for user ID: " + userId,
                    new java.util.ArrayList<>(),
                    LocalDateTime.now()
            );
        }
        
        // Filter to only update unread notifications (optimization)
        List<UserNotificationReceiver> unreadNotifications = notifications.stream()
                .filter(n -> !Boolean.TRUE.equals(n.getIsRead()))
                .collect(java.util.stream.Collectors.toList());
        
        logger.info("Found " + unreadNotifications.size() + " unread notifications out of " + notifications.size() + " total for user ID: " + userId);
        
        // Update all unread notifications to read
        unreadNotifications.forEach(notification -> {
            notification.setIsRead(true);
            notification.setUpdatedDate(LocalDateTime.now());
        });
        
        // Save all updated notifications
        List<UserNotificationReceiver> savedNotifications = userNotificationReceiverRepository.saveAll(unreadNotifications);
        
        logger.info("Successfully marked " + savedNotifications.size() + " notifications as read for user ID: " + userId);
        
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "All notifications marked as read for user ID: " + userId + " (" + savedNotifications.size() + " updated)",
                savedNotifications,
                LocalDateTime.now()
        );
    }

    public ApiResponse<?> readNotificationById(Long notificationId) {
        Long receiverId = userService.getLoggedInUser().getId();
        List<UserNotificationReceiver> notificationReceivers =
                userNotificationReceiverRepository.getAllByNotificationId_AndReceiver(notificationId, receiverId);
        if (!notificationReceivers.isEmpty()) {
            // Update the isRead status in the UserNotificationReceiver
            notificationReceivers.forEach(receiver -> {
                receiver.setIsRead(true);
                receiver.setUpdatedDate(LocalDateTime.now());
            });
            // Save the updated receivers (isRead is on UserNotificationReceiver, not UserNotification)
            userNotificationReceiverRepository.saveAll(notificationReceivers);
            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Notification updated successfully.",
                    notificationReceivers,
                    LocalDateTime.now()
            );
        } else {
            return new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Notification not found.",
                    null,
                    LocalDateTime.now()
            );
        }
    }

    private boolean isOvertimeRequest(Long requestId) {
        return overTimeRequestRepository.existsById(requestId);
    }

    private boolean isRequestIdExist(Long requestId) {
        return userNotificationRepository.existsById(requestId);
    }

    public ApiResponse<?> getNotificationMyRequest(
            int page, int size, String sortDirection
    ) throws Exception {
        User user = userService.getLoggedInUser();
        // For native queries, ORDER BY is handled directly in the SQL query
        // Sort direction is currently hardcoded to DESC in the query
        Pageable pageable = PageRequest.of(page, size);
        List<UserNotificationReceiver> notificationReceivers =
                userNotificationReceiverRepository.getAllNotificationsByReceiverId(user.getId(), pageable);
        if (notificationReceivers.isEmpty()) {
            NotificationListResponseDto emptyData = NotificationListResponseDto.builder()
                    .readCount(0L)
                    .unreadCount(0L)
                    .items(new ArrayList<>())
                    .build();
            return new ApiResponse<>(
                false,
                HttpStatus.NOT_FOUND.value(),
                "Notification not found.",
                emptyData,
                LocalDateTime.now()
            );
        }
        
        // Map to DTO to reduce response size
        long readCount = userNotificationReceiverRepository.countReadByReceiverId(user.getId());
        long unreadCount = userNotificationReceiverRepository.countUnreadByReceiverId(user.getId());
        List<NotificationReceiverResponseDto> items = notificationReceivers.stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
        NotificationListResponseDto data = NotificationListResponseDto.builder()
                .readCount(readCount)
                .unreadCount(unreadCount)
                .items(items)
                .build();
        
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Notification get successfully.",
                data,
                LocalDateTime.now()
        );
    }
    
    private NotificationReceiverResponseDto mapToDto(UserNotificationReceiver receiver) {
        UserNotification notification = receiver.getNotification();
        User sender = notification.getSender();
        User receiverUser = receiver.getReceiver();
        
        NotificationReceiverResponseDto.SimpleUserDto senderDto = NotificationReceiverResponseDto.SimpleUserDto.builder()
                .id(sender.getId())
                .name(sender.getName())
                .fullName(sender.getFullName())
                .profilePhoto(sender.getProfilePhoto())
                .email(sender.getEmail())
                .position(sender.getPosition())
                .build();
        
        NotificationReceiverResponseDto.SimpleUserDto receiverDto = NotificationReceiverResponseDto.SimpleUserDto.builder()
                .id(receiverUser.getId())
                .name(receiverUser.getName())
                .fullName(receiverUser.getFullName())
                .profilePhoto(receiverUser.getProfilePhoto())
                .email(receiverUser.getEmail())
                .position(receiverUser.getPosition())
                .build();
        
        NotificationReceiverResponseDto.NotificationDto notificationDto = NotificationReceiverResponseDto.NotificationDto.builder()
                .notificationId(notification.getNotificationId())
                .title(notification.getTitle())
                .content(notification.getContent())
                .type(notification.getType())
                .status(notification.getStatus())
                .createdDate(notification.getCreatedDate())
                .requestId(notification.getRequestId())
                .sender(senderDto)
                .duration(notification.getDuration())
                .startDate(notification.getStartDate())
                .endDate(notification.getEndDate())
                .isRead(notification.getIsRead())
                .build();
        
        return NotificationReceiverResponseDto.builder()
                .id(receiver.getId())
                .notification(notificationDto)
                .receiver(receiverDto)
                .status(receiver.getStatus())
                .isRead(receiver.getIsRead())
                .createdDate(receiver.getCreatedDate())
                .updatedDate(receiver.getUpdatedDate())
                .build();
    }

    /**
     * Get all notifications where:
     * 1. The logged-in user sent a request (leave/overtime) and it was approved/rejected
     *    - Notification receiver = logged-in user (they are the requester), status = ACCEPTED/REJECTED
     * 2. Someone sent a request to the logged-in user (they need to approve/reject it)
     *    - Notification receiver = logged-in user (they are the approver), status = REQUEST
     */
    public ApiResponse<?> getAllNotificationsForUser(
            int page, int size, String sortDirection
    ) throws Exception {
        User loggedInUser = userService.getLoggedInUser();
        Long userId = loggedInUser.getId();
        
        // Get ALL notifications where logged-in user is the receiver (both REQUEST and ACCEPTED/REJECTED)
        // Filter by: receiver = logged-in user, status = REQUEST or ACCEPTED or REJECTED, type = leave/overtime
        List<UserNotificationReceiver> allNotifications = userNotificationReceiverRepository.findByReceiver_Id(userId).stream()
                .filter(receiver -> receiver.getReceiver() != null && receiver.getReceiver().getId().equals(userId))
                .filter(receiver -> {
                    UserNotification notification = receiver.getNotification();
                    if (notification == null) return false;
                    
                    // Check-in / check-out reminders sent to this person
                    if (notification.getType() != null && notification.getType().startsWith("REMINDER_")) return true;
                    // Include REQUEST, ACCEPTED, and REJECTED status
                    String status = notification.getStatus();
                    if (status == null) return false;
                    if (!status.equals("REQUEST") && !status.equals("ACCEPTED") && !status.equals("REJECTED") && !status.equals("CANCELLED")) {
                        return false;
                    }
                    
                    // Only include leave and overtime notifications
                    String type = notification.getType();
                    if (type == null) return false;
                    return type.equals("ANNUAL_LEAVE") || type.equals("SICK_LEAVE") || 
                           type.equals("MATERNITY_LEAVE") || type.equals("WORK_RELATED_LEAVE") || 
                           type.equals("SPECIAL_LEAVE") || type.equals("WEEK_DAY") || 
                           type.equals("WEEKEND") || type.equals("HOLIDAY");
                })
                .toList();
        
        // Remove duplicates by notificationId (keep the first occurrence)
        Map<Long, UserNotificationReceiver> uniqueNotifications = new LinkedHashMap<>();
        for (UserNotificationReceiver receiver : allNotifications) {
            uniqueNotifications.putIfAbsent(receiver.getNotification().getNotificationId(), receiver);
        }
        
        List<UserNotificationReceiver> combinedNotifications = new ArrayList<>(uniqueNotifications.values());
        
        // Sort by created date
        if ("ASC".equalsIgnoreCase(sortDirection)) {
            combinedNotifications.sort(Comparator.comparing(r -> r.getNotification().getCreatedDate()));
        } else {
            combinedNotifications.sort(Comparator.comparing((UserNotificationReceiver r) -> r.getNotification().getCreatedDate()).reversed());
        }
        
        // Apply pagination
        int totalElements = combinedNotifications.size();
        int start = page * size;
        int end = Math.min(start + size, totalElements);
        List<UserNotificationReceiver> paginatedNotifications = 
                start < totalElements ? combinedNotifications.subList(start, end) : new ArrayList<>();
        
        if (paginatedNotifications.isEmpty()) {
            NotificationListResponseDto emptyData = NotificationListResponseDto.builder()
                    .readCount(0L)
                    .unreadCount(0L)
                    .items(new ArrayList<>())
                    .build();
            return new ApiResponse<>(
                false,
                HttpStatus.NOT_FOUND.value(),
                "Notification not found.",
                emptyData,
                LocalDateTime.now()
            );
        }
        
        // Map to DTO to reduce response size
        long readCount = combinedNotifications.stream().filter(r -> Boolean.TRUE.equals(r.getIsRead())).count();
        long unreadCount = combinedNotifications.size() - readCount;
        List<NotificationReceiverResponseDto> items = paginatedNotifications.stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
        NotificationListResponseDto data = NotificationListResponseDto.builder()
                .readCount(readCount)
                .unreadCount(unreadCount)
                .items(items)
                .build();
        
        return new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Notification get successfully.",
                data,
                LocalDateTime.now()
        );
    }

    // Web Push Methods

    /**
     * Register a web push subscription
     */
    public ApiResponse<?> registerWebPushSubscription(WebPushSubscriptionRequest request) {
        try {
            Long userId = userService.getLoggedInUser().getId();
            WebPushSubscription subscription = webPushService.subscribe(userId, request);

            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Web push subscription registered successfully.",
                    subscription,
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to register web push subscription: " + e.getMessage());
        }
    }

    /**
     * Unregister a web push subscription
     */
    public ApiResponse<?> unregisterWebPushSubscription(String endpoint) {
        // Only a subscription of an employee of the signed-in user's company may be removed.
        Optional<WebPushSubscription> existing = webPushService.findByEndpoint(endpoint);
        if (existing.isPresent() && !ownsUserId(existing.get().getUserId())) {
            throw new com.kosign.bizweb_lms.common.exception.AuthException(HttpStatus.NOT_FOUND, "Not found.");
        }
        try {
            webPushService.unsubscribe(endpoint);

            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Web push subscription unregistered successfully.",
                    null,
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to unregister web push subscription: " + e.getMessage());
        }
    }

    private boolean ownsUserId(Long userId) {
        if (userId == null) return false;
        try {
            currentCompany.ownUser(userId);
            return true;
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            return false;
        }
    }

    /**
     * Web push requested over HTTP: only employees of the signed-in user's company. Without user IDs,
     * it goes to every subscribed employee of that company (never to other companies).
     */
    public ApiResponse<?> sendWebPushNotificationFromRequest(WebPushNotificationRequest request) {
        try {
            if (request.getUserIds() != null && !request.getUserIds().isEmpty()) {
                java.util.Set<Long> own = currentCompany.ownUsers().stream()
                        .map(User::getId).collect(Collectors.toSet());
                List<Long> ownIds = request.getUserIds().stream().filter(own::contains).distinct().toList();
                if (!ownIds.isEmpty()) {
                    webPushService.sendNotificationToUsers(ownIds, request);
                }
            } else {
                webPushService.sendNotificationToOrganization(currentCompany.id(), request);
            }
            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Web push notification sent successfully.",
                    null,
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to send web push notification: " + e.getMessage());
        }
    }

    /**
     * Send web push notification (internal callers: leave/overtime). Sends only to the given users;
     * an empty list sends nothing (it used to broadcast to every subscriber of every company).
     */
    public ApiResponse<?> sendWebPushNotification(WebPushNotificationRequest request) {
        try {
            if (request.getUserIds() != null && !request.getUserIds().isEmpty()) {
                webPushService.sendNotificationToUsers(request.getUserIds(), request);
            } else {
                logger.info("Web push skipped: no recipients given.");
            }

            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Web push notification sent successfully.",
                    null,
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to send web push notification: " + e.getMessage());
        }
    }

    /**
     * Get public VAPID key for client-side subscription
     */
    public ApiResponse<?> getWebPushPublicKey() {
        try {
            String publicKey = String.valueOf(webPushService.getPublicKey());
            Map<String, String> response = new LinkedHashMap<>();
            response.put("publicKey", publicKey);

            return new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Public key retrieved successfully.",
                    response,
                    LocalDateTime.now()
            );
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to get public key: " + e.getMessage());
        }
    }
}