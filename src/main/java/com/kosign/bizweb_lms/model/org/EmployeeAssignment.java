package com.kosign.bizweb_lms.model.org;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Where an employee works, for a period: unit, position, job level, career grade, reporting manager.
 * Every change (transfer, promotion...) ends the current row and starts a new one, so the rows form
 * the employee's history. An employee has one primary assignment at a time and may have more.
 * The current primary assignment is mirrored onto the user (department, position) for older code.
 */
@Getter
@Setter
@Entity
@Table(name = "org_employee_assignment", indexes = {
        @Index(name = "ix_assignment_org_user", columnList = "org_id, user_id"),
        @Index(name = "ix_assignment_unit", columnList = "unit_id"),
        @Index(name = "ix_assignment_position", columnList = "position_id")})
public class EmployeeAssignment {

    public enum EmploymentType { FULL_TIME, PART_TIME, CONTRACT, INTERN, TEMPORARY }

    public enum ChangeType { HIRE, TRANSFER, PROMOTION, DEMOTION, REASSIGNMENT, ADDITIONAL, UPDATE, END }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "unit_id")
    private Long unitId;

    @Column(name = "position_id")
    private Long positionId;

    @Column(name = "job_level_id")
    private Long jobLevelId;

    @Column(name = "career_grade_id")
    private Long careerGradeId;

    @Column(name = "reporting_manager_id")
    private Long reportingManagerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 20)
    private EmploymentType employmentType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Last day of the assignment; null while it is current. */
    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", length = 20)
    private ChangeType changeType;

    @Column(length = 500)
    private String reason;

    @Column(name = "created_by")
    private Long createdBy;

    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public boolean isCurrentOn(LocalDate day) {
        return !startDate.isAfter(day) && (endDate == null || !endDate.isBefore(day));
    }
}
