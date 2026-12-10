package com.kosign.bizweb_lms.model;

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
}