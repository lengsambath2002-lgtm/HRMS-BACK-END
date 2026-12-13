package com.kosign.bizweb_lms.notification.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
//@Table(name = "notification_tokens")
@Table(name = "device_tokens")
public class NotificationModel {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;
    private Long userId;
    private String deviceToken;
    private String model;
    private String osType;
    private String osVersion;
}
