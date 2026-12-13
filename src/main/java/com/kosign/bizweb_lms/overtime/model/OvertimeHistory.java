package com.kosign.bizweb_lms.overtime.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Data
@NoArgsConstructor
@Table(name = "overtime_history")
public class OvertimeHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "overtime_id", nullable = false)
    private Overtime overtimeRequest;

    @Column(name = "modification_timestamp", nullable = false)
    private LocalDateTime modificationTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false)
    private OverTimeStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", nullable = false)
    private OverTimeStatus currentStatus;

    @Column(name = "modification_reason")
    private String modificationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modified_by_id", nullable = false)
    private User modifiedBy;

    @Column(name = "previous_request_date")
    private LocalDate previousRequestDate;

    @Column(name = "current_request_date")
    private LocalDate currentRequestDate;

    @Column(name = "previous_overtime_date")
    private LocalDate previousOvertimeDate;

    @Column(name = "current_overtime_date")
    private LocalDate currentOvertimeDate;

    @Column(name = "previous_start_time")
    private LocalTime previousStartTime;

    @Column(name = "current_start_time")
    private LocalTime currentStartTime;

    @Column(name = "previous_end_time")
    private LocalTime previousEndTime;

    @Column(name = "current_end_time")
    private LocalTime currentEndTime;

    @Column(name = "previous_duration")
    private String previousDuration;

    @Column(name = "current_duration")
    private String currentDuration;
}


