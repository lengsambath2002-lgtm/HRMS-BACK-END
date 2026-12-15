package com.lsb.hrms.request.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** A request form HR made (allowance, sport, trip, attendance correction, ...): its name and fields. */
@Getter
@Setter
@Entity
@Table(name = "request_form")
public class RequestForm {

    /** A form of free fields. */
    public static final String CUSTOM = "CUSTOM";
    /** Fixes a day's check-in / check-out when approved (fields date, checkIn, checkOut always there). */
    public static final String ATTENDANCE_CORRECTION = "ATTENDANCE_CORRECTION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(length = 40)
    private String icon;

    @Column(length = 16)
    private String color;

    @Column(nullable = false, length = 30)
    private String kind = CUSTOM;

    /** JSON list of fields: {key, label, type, required, options, currency, help}. */
    @Column(name = "fields_json", nullable = false, columnDefinition = "text")
    private String fieldsJson;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
