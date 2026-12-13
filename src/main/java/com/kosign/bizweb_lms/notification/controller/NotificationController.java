package com.kosign.bizweb_lms.notification.controller;

import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.notification.dto.RegisterDeviceTokenReq;
import com.kosign.bizweb_lms.notification.dto.WebPushNotificationRequest;
import com.kosign.bizweb_lms.notification.dto.WebPushSubscriptionRequest;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.notification.service.NotificationService;
import com.kosign.bizweb_lms.employee.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Notification-Controller", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
@RequestMapping("/notification")
public class NotificationController {
    private final NotificationService notificationService;
    private final UserService userService;

    public NotificationController(NotificationService notificationService, UserService userService) {
        this.notificationService = notificationService;
        this.userService = userService;
    }
    @GetMapping("/firebase/status")
    @Operation(summary = "Check Firebase connection status", description = "Verifies Firebase configuration and connectivity")
    public ResponseEntity<?> checkFirebaseStatus() {
        return ResponseEntity.ok(notificationService.checkFirebaseStatus());
    }

    @PostMapping("/register")
    @Operation(summary = "Register device token", description = "Registers a device token for push notifications")
    public ApiResponse<?> registerDeviceToken(@RequestBody RegisterDeviceTokenReq request) {
        return notificationService.registerDeviceToken(request);
    }
    @PostMapping("/push")
    @Operation(summary = "Push notification", description = "Sends a push notification to users")
    public ApiResponse<?> pushNotification(@RequestBody NotificationRequest request) {
        return notificationService.pushNotificationFromRequest(request);
    }

    @GetMapping("/getAllNotification")
    @Operation(summary = "Get all notifications by user", description = "Retrieves all notifications where the logged-in user sent a request (approved/rejected) or received a request and approved/rejected it")
    public ResponseEntity<?> getAllNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) throws Exception {
        return ResponseEntity.ok(notificationService.getAllNotificationsForUser(
                page, size, sortDirection
        ));
    }

    @GetMapping("/get/notification/{notificationId}")
    @Operation(summary = "Get notification by ID", description = "Retrieves a specific notification by its ID")
    public ResponseEntity<?> getNotificationById(@PathVariable("notificationId") Long notificationId) {
        return ResponseEntity.ok(notificationService.getNotificationById(notificationId));
    }

    @GetMapping("/get/notification/department")
    @Operation(summary = "Get notifications by department", description = "Retrieves all notifications for users in the logged-in user's department")
    public ResponseEntity<?> getNotificationByDepartment(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) throws Exception {
        return ResponseEntity.ok(notificationService.getNotificationsByDepartment(page, size, sortDirection));
    }



    @PutMapping("/readAllNotification")
    @Operation(summary = "Mark all notifications as read", description = "Marks all notifications as read for the logged-in user")
    public ResponseEntity<?> markAllNotificationRead() {
        return ResponseEntity.ok(notificationService.markAllNotificationRead());
    }

    @PutMapping("/readNotification/{notificationId}")
    @Operation(summary = "Mark notification as read", description = "Marks a specific notification as read by its ID")
    public ResponseEntity<?> markNotificationRead(@PathVariable Long notificationId) {
        return ResponseEntity.ok(notificationService.readNotificationById(notificationId));
    }

    @GetMapping("/my_request")
    @Operation(summary = "Get my request notifications", description = "Retrieves all notifications related to the logged-in user's requests")
    public ResponseEntity<?> getMyRequest(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) throws Exception {
        return ResponseEntity.ok(notificationService.getNotificationMyRequest(page,size, sortDirection));
    }

    // Web Push Endpoints

    @GetMapping("/web-push/public-key")
    @Operation(summary = "Get web push public key", description = "Retrieves the public VAPID key for web push subscription")
    public ResponseEntity<?> getWebPushPublicKey() {
        return ResponseEntity.ok(notificationService.getWebPushPublicKey());
    }

    @PostMapping("/web-push/subscribe")
    @Operation(summary = "Subscribe to web push", description = "Registers a web push subscription for the logged-in user")
    public ResponseEntity<?> subscribeWebPush(@RequestBody WebPushSubscriptionRequest request) {
        return ResponseEntity.ok(notificationService.registerWebPushSubscription(request));
    }

    @DeleteMapping("/web-push/unsubscribe")
    @Operation(summary = "Unsubscribe from web push", description = "Unregisters a web push subscription")
    public ResponseEntity<?> unsubscribeWebPush(@RequestParam String endpoint) {
        return ResponseEntity.ok(notificationService.unregisterWebPushSubscription(endpoint));
    }

    @PostMapping("/web-push/send")
    @Operation(summary = "Send web push notification", description = "Sends a web push notification to specified users or all subscribed users")
    public ResponseEntity<?> sendWebPushNotification(@RequestBody WebPushNotificationRequest request) {
        return ResponseEntity.ok(notificationService.sendWebPushNotificationFromRequest(request));
    }
}
