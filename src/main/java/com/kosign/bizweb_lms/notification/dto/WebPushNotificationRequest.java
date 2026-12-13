package com.kosign.bizweb_lms.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebPushNotificationRequest {
    private String title;
    private String body;
    private String icon;
    private String badge;
    private String image;
    private String url;
    private List<Long> userIds; // Optional: send to specific users, if null send to all
}

