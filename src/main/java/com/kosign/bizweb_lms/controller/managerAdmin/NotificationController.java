//package com.kosign.bizweb_lms.controller.managerAdmin;
//
//import com.kosign.bizweb_lms.dto.NotificationRequest;
//import com.kosign.bizweb_lms.dto.RegisterDeviceTokenReq;
//import com.kosign.bizweb_lms.response.ApiResponse;
//import com.kosign.bizweb_lms.service.notification.NotificationService;
//import io.swagger.v3.oas.annotations.Operation;
//import io.swagger.v3.oas.annotations.tags.Tag;
//import org.springframework.web.bind.annotation.*;
//@RestController
//@Tag(name = "Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
//@RequestMapping("/manager/admin/notification")
//public class NotificationController {
//    private final NotificationService notificationService;
//    public NotificationController(NotificationService notificationService) {
//        this.notificationService = notificationService;
//    }
//    @PostMapping("/register")
//    @Operation(summary = "register device token")
//    public ApiResponse<?> registerDeviceToken(@RequestBody RegisterDeviceTokenReq request) {
//        return notificationService.registerDeviceToken(request);
//    }
//    @PostMapping("/push")
//    @Operation(summary = "push notification")
//    public ApiResponse<?> pushNotification(@RequestBody NotificationRequest request) {
//        return notificationService.pushNotification(request);
//    }
//}
