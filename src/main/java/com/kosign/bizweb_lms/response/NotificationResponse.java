package com.kosign.bizweb_lms.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
@AllArgsConstructor
@NoArgsConstructor
@Data
public class NotificationResponse {
    private String title;
    private String body;
    private Integer appId;
    private Integer countSuccess;
}
