package com.kosign.bizweb_lms.model.checkin;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** A fingerprint / face / card scanner that sends punches with its own secret key. */
@Getter
@Setter
@Entity
@Table(name = "attendance_machine", indexes = {
        @Index(name = "ix_att_machine_org", columnList = "org_id"),
        @Index(name = "ux_att_machine_key", columnList = "key_hash", unique = true)
})
public class AttendanceMachine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "serial_no", length = 120)
    private String serialNo;

    /** Where the machine stands (optional). */
    @Column(name = "location_id")
    private Long locationId;

    /** SHA-256 of the machine key; the key itself is shown once when created. */
    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    /** First characters of the key, to recognise it. */
    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @Column(nullable = false)
    private boolean active = true;

    private LocalDateTime lastSeenAt;
    private Long punchCount = 0L;
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        if (punchCount == null) punchCount = 0L;
    }
}
