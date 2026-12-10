package com.kosign.bizweb_lms.model.checkin;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** A place people check in at: a point and a radius. A company may have several. */
@Getter
@Setter
@Entity
@Table(name = "work_location", indexes = @Index(name = "ix_work_location_org", columnList = "org_id"))
public class WorkLocation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 300)
    private String address;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    /** How far from the point (metres) a mobile check-in is accepted. */
    @Column(name = "radius_m", nullable = false)
    private Integer radiusMeters;

    @Column(nullable = false)
    private boolean active = true;

    /** Signs the rotating QR codes shown at this location; never sent to clients. */
    @Column(name = "qr_secret", nullable = false, length = 64)
    private String qrSecret;

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
