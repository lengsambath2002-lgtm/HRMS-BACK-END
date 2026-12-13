package com.kosign.bizweb_lms.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
@AllArgsConstructor
@NoArgsConstructor
@Data
public class NotificationRequest {
    private String title;
    private String body;
    private String image;
//    private String versionNumber;
//    private String osType;
//    private String environmentType;
    private List<String> token;
}
