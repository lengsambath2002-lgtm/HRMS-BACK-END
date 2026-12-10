package com.kosign.bizweb_lms.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "organization")
public class Organization {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_SUSPENDED = "SUSPENDED";

    @Id
    @Column(nullable = false)
    private String id;
    private String name;
    private Double lat;
    private Double lng;
    private Double range;

    /** Code employees enter when they sign up (e.g. KOSIGN-4821). */
    @Column(unique = true, length = 40)
    private String code;

    /** PENDING until a platform admin approves the company; null is treated as ACTIVE (existing companies). */
    @Column(length = 20)
    private String status;

    @JsonIgnore
    private String contactEmail;
    @JsonIgnore
    private String contactPhone;
    @JsonIgnore
    @Column(length = 500)
    private String address;
    @JsonIgnore
    @Column(length = 500)
    private String rejectReason;

    private LocalDateTime createdAt;
    private LocalDateTime approvedAt;

    /** Company logo as a data URL (PNG, JPEG or WebP); served only by the branding endpoints. */
    @JsonIgnore
    @Column(name = "logo", columnDefinition = "text")
    private String logo;

    /** Main colour of the company's screens, like #596AF4. */
    @Column(name = "brand_color", length = 7)
    private String brandColor;

    @JsonIgnore
    public boolean isActive() {
        return status == null || STATUS_ACTIVE.equals(status);
    }
}
