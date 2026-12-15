package com.lsb.hrms.org.model;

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
    /** Closed by a platform admin: nobody can sign in; data is kept for the retention period, then anonymised. */
    public static final String STATUS_CLOSED = "CLOSED";

    @Id
    @Column(nullable = false)
    private String id;
    private String name;
    private Double lat;
    private Double lng;
    private Double range;

    /** Check-in methods the company allows, comma separated: MOBILE, QR, MACHINE. Null = MOBILE,QR. */
    @Column(name = "check_in_methods", length = 60)
    private String checkInMethods;

    /** When attendance terminals are read: AUTO (default schedule) or CUSTOM. Null = AUTO. */
    @Column(name = "machine_sync_mode", length = 10)
    private String machineSyncMode;

    /** CUSTOM read times, "HH:mm" comma separated. */
    @Column(name = "machine_sync_times", length = 200)
    private String machineSyncTimes;

    /** CUSTOM read days, comma separated MON..SUN. */
    @Column(name = "machine_sync_days", length = 40)
    private String machineSyncDays;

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

    /** Square company icon (data URL), shown where there is no room for the logo, e.g. the collapsed sidebar. */
    @JsonIgnore
    @Column(name = "icon", columnDefinition = "text")
    private String icon;

    /** Main colour of the company's screens, like #596AF4. */
    @Column(name = "brand_color", length = 7)
    private String brandColor;

    /**
     * Email domains whose Google accounts may use "Sign in with Google" for this company, comma-separated
     * (e.g. "acme.com,acme.com.kh"). Empty: any Google account whose email matches an employee.
     */
    @Column(name = "google_domains", length = 500)
    private String googleDomains;

    /** Work schedule (seting_hours id) given to new employees. Empty: the company's first schedule. */
    @Column(name = "default_hour_set_id")
    private Long defaultHourSetId;

    /** Tax ID (TIN). Unique across companies; set by HR in Settings > Company. */
    @JsonIgnore
    @Column(name = "tax_id", length = 40, unique = true)
    private String taxId;

    /** HR contact shown to employees ("Contact HR"). Empty fields show N/A. */
    @JsonIgnore
    @Column(name = "hr_contact_name", length = 150)
    private String hrContactName;
    @JsonIgnore
    @Column(name = "hr_contact_title", length = 150)
    private String hrContactTitle;
    @JsonIgnore
    @Column(name = "hr_contact_phone", length = 40)
    private String hrContactPhone;
    @JsonIgnore
    @Column(name = "hr_contact_email", length = 150)
    private String hrContactEmail;

    /** Company seal (data URL), stamped on certificates and printed HR documents. */
    @JsonIgnore
    @Column(name = "seal", columnDefinition = "text")
    private String seal;

    /** Plan name (TRIAL, STARTER, STANDARD, ENTERPRISE). Null: an older company with no plan and no limit. */
    @Column(name = "plan", length = 20)
    private String plan;

    /** Most active employees the plan allows. Null: no limit. */
    @Column(name = "employee_limit")
    private Integer employeeLimit;

    /** Last day of the free trial (plan TRIAL). */
    @Column(name = "trial_ends_at")
    private java.time.LocalDate trialEndsAt;

    /** When the company was closed; its people's personal data is anonymised after the retention period. */
    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    /** When the personal data of a closed company was anonymised. */
    @Column(name = "data_deleted_at")
    private LocalDateTime dataDeletedAt;

    @JsonIgnore
    public boolean isActive() {
        return status == null || STATUS_ACTIVE.equals(status);
    }
}
