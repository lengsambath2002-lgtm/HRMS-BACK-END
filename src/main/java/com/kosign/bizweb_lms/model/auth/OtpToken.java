package com.kosign.bizweb_lms.model.auth;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** One-time code sent by email (login, forgot password, attendance confirmation, account deletion). */
@Entity
@Table(name = "auth_otp", indexes = @Index(name = "idx_auth_otp_user_org", columnList = "user_id, org_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "org_id", nullable = false, length = 50)
    private String orgId;

    /** SHA-256 hex of the code; the code itself is never stored. */
    @Column(nullable = false, length = 64)
    private String codeHash;

    @Column(nullable = false, length = 30)
    private String purpose;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private boolean used;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
