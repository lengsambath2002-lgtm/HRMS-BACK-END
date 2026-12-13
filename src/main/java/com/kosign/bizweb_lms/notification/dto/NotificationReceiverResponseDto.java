package com.kosign.bizweb_lms.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationReceiverResponseDto {
    private Long id;
    private NotificationDto notification;
    private SimpleUserDto receiver;
    private String status;
    private Boolean isRead;
    private LocalDateTime createdDate;
    private LocalDateTime updatedDate;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationDto {
        private Long notificationId;
        private String title;
        private String content;
        private String type;
        private String status;
        private LocalDateTime createdDate;
        private Long requestId;
        private SimpleUserDto sender;
        private String duration;
        private LocalDate startDate;
        private LocalDate endDate;
        private Boolean isRead;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SimpleUserDto {
        private Long id;
        private String name;
        private String fullName;
        private String profilePhoto;
        private String email;
        private String position;
    }
}

