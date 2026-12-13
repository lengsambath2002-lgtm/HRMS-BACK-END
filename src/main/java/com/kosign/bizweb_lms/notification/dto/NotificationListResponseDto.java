package com.kosign.bizweb_lms.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationListResponseDto {
    private Long readCount;
    private Long unreadCount;
    private List<NotificationReceiverResponseDto> items;
}
