package com.kosign.bizweb_lms.device.model;

import com.kosign.bizweb_lms.device.model.DeviceStatus;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Data
@Table(name = "device_session")
public class DeviceSession {
    @Id
    @GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", nullable = false)
    private String deviceId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "internal_id")
    private String internalId;

    @Column(name = "username")
    private String username;

    @Column(name = "os_type")
    private String osType;


    @Column(name = "model")
    private String model;

    @Column(name = "os_version")
    private String osVersion;

    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private DeviceStatus status;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

}
