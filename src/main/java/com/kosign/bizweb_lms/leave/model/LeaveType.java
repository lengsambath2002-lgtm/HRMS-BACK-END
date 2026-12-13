package com.kosign.bizweb_lms.leave.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;

@Entity
@Data
@AllArgsConstructor
@RequiredArgsConstructor
@Table(name = "leave_type")
public class LeaveType {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private Double defaultBalanceDay;
    @Column(nullable = false)
    private String description;

    /** Null for the standard types every company has; set for a type one company added itself. */
    @Column(name = "org_id", length = 64)
    private String orgId;

    public LeaveType(String id, String name, Double defaultBalanceDay, String description) {
        this.id = id;
        this.name = name;
        this.defaultBalanceDay = defaultBalanceDay;
        this.description = description;
    }
}