package com.lsb.hrms.auth.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Login account owned by HRMS.
 * <p>
 * One row per login ID per organization. A row is created either by employee
 * self sign-up (requestStatus = N, waiting for HR approval) or automatically for
 * employees that already exist in the {@code users} table (requestStatus = Y).
 */
@Entity
@Table(name = "auth_account",
        uniqueConstraints = @UniqueConstraint(name = "uk_auth_account_user_org", columnNames = {"user_id", "org_id"}),
        indexes = @Index(name = "idx_auth_account_email", columnList = "email"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthAccount {

    /** Sign-up request waiting for HR approval. */
    public static final String STATUS_PENDING = "N";
    /** Approved: the employee may log in. */
    public static final String STATUS_APPROVED = "Y";
    /** Removed by HR. */
    public static final String STATUS_REMOVED = "R";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Login ID (same value as users.login_id). */
    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    /** Organization (company) ID, a.k.a. useInttId. */
    @Column(name = "org_id", nullable = false, length = 50)
    private String orgId;

    private String email;
    private String fullName;
    private String phone;
    private String phoneCountryCode;
    private String deptCode;
    private String deptName;
    private String position;
    private String empNo;
    @Column(length = 1000)
    private String profilePhoto;

    /** BCrypt hash. Null until a password is set (temporary password or reset by email OTP). */
    private String passwordHash;

    @Column(nullable = false)
    private boolean mustChangePassword;

    @Column(nullable = false)
    private int failedCount;

    @Column(nullable = false)
    private boolean locked;

    @Column(nullable = false)
    private boolean enabled;

    /** N = pending, Y = approved, R = removed. Exposed to the UI as "isUsed". */
    @Column(name = "request_status", nullable = false, length = 1)
    private String requestStatus;

    /** Set after a successful OTP / temporary-password login; allows one password change until this time. */
    private LocalDateTime passwordChangeAllowedUntil;

    /** Platform admins only: after a correct password, the emailed code may finish the sign-in until this time. */
    private LocalDateTime secondStepUntil;

    /** Authenticator app (TOTP) secret, encrypted (see TotpService). Set once the first code is confirmed. */
    @Column(name = "totp_secret", length = 255)
    private String totpSecret;

    /** A secret being set up: shown as a QR code, moved to totpSecret when a code from the app matches. */
    @Column(name = "totp_pending_secret", length = 255)
    private String totpPendingSecret;

    /** The last authenticator time step used, so a code cannot be used twice. */
    @Column(name = "totp_last_step")
    private Long totpLastStep;

    private LocalDateTime lastLoginAt;

    /** Platform super-admin: approves or rejects new companies. Set via app.platform.admin-ids. */
    @Column(columnDefinition = "boolean default false")
    private Boolean platformAdmin;

    /** True when sign-in may (and, for platform admins, does) ask for an authenticator app code. */
    public boolean hasAuthenticator() {
        return totpSecret != null && !totpSecret.isBlank();
    }

    public boolean isPlatformAdmin() {
        return Boolean.TRUE.equals(platformAdmin);
    }

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
