package com.kosign.bizweb_lms.common.async;

import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.model.Leave;
import com.kosign.bizweb_lms.leave.model.LeaveHistory;
import com.kosign.bizweb_lms.leave.repository.LeaveHistoryRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveRepository;
import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import com.kosign.bizweb_lms.notification.repository.NotificationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationReceiverRepository;
import com.kosign.bizweb_lms.overtime.repository.OverTimeRequestRepository;

import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;import com.kosign.bizweb_lms.overtime.model.Overtime;import com.kosign.bizweb_lms.auth.service.EmailService;
import com.kosign.bizweb_lms.notification.service.NotificationService;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class ServiceAsync {

    private final NotificationRepository notificationRepository;
    private final LeaveHistoryRepository leaveHistoryRepository;
    private final UserRepository userRepository;
    private final LeaveRepository leaveRepository;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final UserNotificationReceiverRepository userNotificationReceiverRepository;

    private final EmailService emailService;
    private final NotificationService notificationService;

    @Async
    public void saveLeaveHistoryRecordAsync(List<Leave> leaves, User loggedInUser){
        System.out.println("🧵 Async method started: saveLeaveHistoryRecordAsync, Thread: " + Thread.currentThread().getName());
        leaves.forEach(leave -> {
            try{
                LeaveHistory leaveHistory = new LeaveHistory();
                leaveHistory.setLeave(leave);
                leaveHistory.setCurrentStatus(leave.getStatus());
                leaveHistory.setPreviousStatus(leave.getStatus());
                leaveHistory.setPreviousStartDate(leave.getStartDate());
                leaveHistory.setCurrentStartDate(leave.getStartDate());
                leaveHistory.setPreviousEndDate(leave.getEndDate());
                leaveHistory.setCurrentEndDate(leave.getEndDate());
                leaveHistory.setPreviousWorkDayFraction(leave.getWorkDayFraction());
                leaveHistory.setCurrentWorkDayFraction(leave.getWorkDayFraction());
                leaveHistory.setModificationTimestamp(LocalDateTime.now());
                leaveHistory.setModifiedBy(loggedInUser);

                leaveHistoryRepository.save(leaveHistory);

                System.out.println("✅ Leave history saved for Leave ID: " + leave.getId());
            }catch (Exception e){
                System.err.println("❌ Failed to save leave history for Leave ID: " + leave.getId() + " - " + e.getMessage());
            }
        });
    }

    /**
     * This method will be working in the background (synchronously)
     * @param items
     */
    @Async
    public <T> void sendBulkLeaveApprovalEmailAsync(List<T> items, boolean isHR) {
        System.out.println("🧵 Async method started: sendBulkLeaveApprovalEmailAsync, Thread: " + Thread.currentThread().getName());

        if (!items.isEmpty()) {
            items.forEach(item -> {
                try {
                    String recipientEmail;
                    String userName;
                    String status;
                    String details;
                    int numberOfManager;
                    int numberOfApproval;

                    if (item instanceof Leave leave) {
                        recipientEmail = leave.getUser().getEmail();
                        userName       = leave.getUser().getFullName();
                        status         = leave.getStatus().toString();
                        details        = "Start Time: " + leave.getStartDate() + "\n" +
                                        "End Time: " + leave.getEndDate() + "\n\n" +
                                        "Type: " + leave.getLeaveType().getId() + "\n\n" +
                                        "Reason: " + leave.getReason();
                        numberOfManager  = leaveRepository.getNumberOfManager(leave.getId());
                        numberOfApproval = leaveRepository.getManagerApproved(leave.getId());

                    } else if (item instanceof Overtime overtime) {
                        recipientEmail = overtime.getUser().getEmail();
                        userName        = overtime.getUser().getFullName();
                        status          = overtime.getStatus().toString();
                        details         = "Start Time: " + overtime.getStartTime() + "\n" +
                                        "End Time: " + overtime.getEndTime() + "\n\n" +
                                        "Type: " + overtime.getOverTimeType() + "\n\n" +
                                        "Reason: " + overtime.getReason();
                        numberOfManager  = overTimeRequestRepository.getNumberOfManager(overtime.getId());
                        numberOfApproval = overTimeRequestRepository.getManagerApproved(overtime.getId());

                    } else {
                        return; // Skip if item is of an unknown type
                    }


                    String subject = "Leave Request " + status;
                    String message = "Dear " + userName + ",\n\n" +
                            "Your request has been " + status + ".\n" +
                            "Details:\n" + details + "\n\n" +
                            "Best Regards,\nKosign";

                    if (isHR || numberOfManager == 1 || (numberOfManager == 2 && numberOfApproval == numberOfManager)){
                        emailService.sendEmail(recipientEmail, subject, message);
                        System.out.println("✅💌 mail sent successfully to: " + recipientEmail);
                    }

                } catch (Exception e) {
                    System.out.println("❌ Failed to send email: " + e.getMessage());
                }
            });
        }
    }

    @Async
    public <T> void sendBulkNotificationAsync(List<T> items, User loggedInUser, boolean isHR) {
        System.out.println("🧵 Async method started: sendBulkNotificationAsync, Thread: " + Thread.currentThread().getName());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy");

        if (items.isEmpty()) return;

        items.forEach(item -> {
            try {
                int numberOfManager= 0;
                int numberOfApproval= 0;

                if (item instanceof Leave leave){
                    numberOfManager  = leaveRepository.getNumberOfManager(leave.getId());
                    numberOfApproval = leaveRepository.getManagerApproved(leave.getId());
                }else if (item instanceof Overtime request){
                    numberOfManager  = overTimeRequestRepository.getNumberOfManager(request.getId());
                    numberOfApproval = overTimeRequestRepository.getManagerApproved(request.getId());
                }


                UserNotification data = extractNotificationData(item, formatter, loggedInUser);

                UserNotification userNotification = notificationService.savedUserNotification(data);

                User receiver = userRepository.findById(userNotification.getRequestId()).orElseThrow(() -> new NotFoundExceptionClass("UserId not found"));

                UserNotificationReceiver userNotificationReceiver =  userNotificationReceiverRepository.save(
                        createAndSaveUserNotificationReceiver(userNotification, receiver, data.getStatus()));

                List<String> tokens = notificationRepository.findByUserId(userNotificationReceiver.getReceiver().getId()).stream()
                        .map(NotificationModel::getDeviceToken)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());

                userNotification.setReceivers(List.of(userNotificationReceiver));
                notificationService.savedUserNotification(userNotification);

                if (isHR || numberOfManager == 1 || (numberOfApproval == numberOfManager)){
                    sendPushNotification(tokens, userNotification,  loggedInUser.getProfilePhoto());
                    System.out.println("✅💌 Notification sent successfully to: " + userNotification.getReceivers().toString());
                }

            } catch (Exception e) {
                System.out.println("❌ Failed to send notification: " + e.getMessage());
            }
        });
    }

    private UserNotification extractNotificationData(Object item, DateTimeFormatter formatter, User loggedInUser) {
        UserNotification userNotification = new UserNotification();
        if (item instanceof Leave leave) {
            userNotification.setType(leave.getLeaveType().getName());
            userNotification.setTitle(leave.getLeaveType().getName());
            userNotification.setDuration(String.valueOf(leave.getWorkDayFraction()));
            userNotification.setStartDate(leave.getStartDate());
            userNotification.setEndDate(leave.getEndDate());
            userNotification.setContent("Request leave for " + leave.getWorkDayFraction() +
                            " days off on " + leave.getStartDate().format(formatter) +
                            " - " + leave.getEndDate().format(formatter) + "\nReason: " + leave.getReason()); // Adjust content as needed
            userNotification.setSender(loggedInUser); // Set sender as logged-in user
            userNotification.setStatus(leave.getStatus().toString());
            userNotification.setCreatedDate(LocalDateTime.now());
            userNotification.setRequestId(leave.getUser().getId());

        } else if (item instanceof Overtime overtime) {
            userNotification.setType(overtime.getOverTimeType().name());
            userNotification.setTitle("Your Overtime");
            userNotification.setDuration(overtime.getDuration());
            userNotification.setStartDate(overtime.getRequestDate());
            userNotification.setEndDate(overtime.getOvertimeDate());
            userNotification.setContent("Your request overtime for "+overtime.getDuration()+
                    " hours on "+overtime.getRequestDate().format(formatter)+"."+"\nReason is "+overtime.getReason());
            userNotification.setSender(loggedInUser);
            userNotification.setStatus(String.valueOf(overtime.getStatus()));
            userNotification.setCreatedDate(LocalDateTime.now());
            userNotification.setRequestId(overtime.getUser().getId());
        }
        return userNotification;
    }

    private UserNotificationReceiver createAndSaveUserNotificationReceiver(UserNotification notification, User receiver, String status) {
        UserNotificationReceiver receiverRecord = new UserNotificationReceiver();
        receiverRecord.setNotification(notification);
        receiverRecord.setReceiver(receiver);
        receiverRecord.setStatus(status);
        receiverRecord.setCreatedDate(LocalDateTime.now());
        return receiverRecord;
    }

    private void sendPushNotification(List<String> tokens, UserNotification userNotification, String profilePhoto) {
        if (!tokens.isEmpty()) {
            NotificationRequest request = new NotificationRequest();
            request.setTitle(userNotification.getTitle());
            request.setBody(userNotification.getContent());
            request.setImage(profilePhoto);
            request.setToken(tokens);
            notificationService.pushNotification(request);
        } else {
            System.out.println("No valid device tokens available for notification.");
        }
    }
}
