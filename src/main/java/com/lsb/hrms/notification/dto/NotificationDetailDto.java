package com.lsb.hrms.notification.dto;

import com.lsb.hrms.notification.model.UserNotification;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One notification as its sender or a receiver sees it: what it says and which request it points to.
 * The sender is only a name, never their full employee record.
 */
public record NotificationDetailDto(
        Long notificationId,
        String title,
        String content,
        String type,
        String status,
        LocalDateTime createdDate,
        Long requestId,
        String duration,
        LocalDate startDate,
        LocalDate endDate,
        Long senderId,
        String senderName) {

    public static NotificationDetailDto of(UserNotification n) {
        var s = n.getSender();
        String name = s == null ? null : (s.getFullName() != null ? s.getFullName() : s.getName());
        return new NotificationDetailDto(n.getNotificationId(), n.getTitle(), n.getContent(), n.getType(),
                n.getStatus(), n.getCreatedDate(), n.getRequestId(), n.getDuration(), n.getStartDate(),
                n.getEndDate(), s == null ? null : s.getId(), name);
    }
}
