package com.kosign.bizweb_lms.leave.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Data
@NoArgsConstructor
@Table(name = "leave_history")
public class LeaveHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leave_id", nullable = false)
    private Leave leave;

    @Column(name = "modification_timestamp", nullable = false)
    private LocalDateTime modificationTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false)
    private LeaveStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", nullable = false)
    private LeaveStatus currentStatus;

    @Column(name = "modification_reason")
    private String modificationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modified_by_id", nullable = false)
    private User modifiedBy;

    @Column(name = "previous_start_date")
    private LocalDate previousStartDate;

    @Column(name = "current_start_date")
    private LocalDate currentStartDate;

    @Column(name = "previous_end_date")
    private LocalDate previousEndDate;

    @Column(name = "current_end_date")
    private LocalDate currentEndDate;

    @Column(name = "previous_work_day_fraction")
    private Double previousWorkDayFraction;

    @Column(name = "current_work_day_fraction")
    private Double currentWorkDayFraction;
}