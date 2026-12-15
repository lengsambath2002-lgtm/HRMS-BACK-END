package com.lsb.hrms.platform.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** One action a platform admin took on a company: who, what, when and why. Never edited or deleted. */
@Getter
@Setter
@Entity
@Table(name = "platform_activity", indexes = {
        @Index(name = "ix_platform_activity_org_time", columnList = "org_id, created_at"),
        @Index(name = "ix_platform_activity_time", columnList = "created_at")})
public class PlatformActivity {
    public static final String APPROVE = "APPROVE";
    public static final String REJECT = "REJECT";
    public static final String SUSPEND = "SUSPEND";
    public static final String REACTIVATE = "REACTIVATE";
    public static final String EDIT = "EDIT";
    public static final String RESET_PASSWORD = "RESET_PASSWORD";
    public static final String ADMIN_GRANT = "ADMIN_GRANT";
    public static final String ADMIN_REVOKE = "ADMIN_REVOKE";
    public static final String PLAN = "PLAN";
    public static final String CLOSE = "CLOSE";
    public static final String REOPEN = "REOPEN";
    /** A platform admin downloaded a copy of the company's data. */
    public static final String EXPORT = "EXPORT";
    /** Personal data of a closed company anonymised after the retention period (by the system). */
    public static final String DATA_DELETED = "DATA_DELETED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(name = "actor_user_id", length = 100)
    private String actorUserId;

    @Column(name = "actor_org_id", length = 64)
    private String actorOrgId;

    @Column(name = "actor_name", length = 200)
    private String actorName;

    @Column(name = "target_user_id", length = 100)
    private String targetUserId;

    @Column(length = 1000)
    private String reason;

    @Column(length = 2000)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
