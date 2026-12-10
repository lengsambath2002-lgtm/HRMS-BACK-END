package com.kosign.bizweb_lms.model.org;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A job position in a unit ("Senior Accountant" in Finance), with how many people it is meant for.
 * Vacancies = headcount - employees currently holding it.
 */
@Getter
@Setter
@Entity
@Table(name = "org_job_position",
        uniqueConstraints = @UniqueConstraint(name = "uk_job_position_org_code", columnNames = {"org_id", "code"}),
        indexes = {@Index(name = "ix_job_position_org", columnList = "org_id"),
                @Index(name = "ix_job_position_unit", columnList = "unit_id")})
public class JobPosition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 120)
    private String title;

    /** Unit the position belongs to (department table). */
    @Column(name = "unit_id")
    private Long unitId;

    @Column(name = "job_level_id")
    private Long jobLevelId;

    @Column(name = "career_grade_id")
    private Long careerGradeId;

    /** Position this one reports to (the reporting line between positions). */
    @Column(name = "reports_to_position_id")
    private Long reportsToPositionId;

    @Column(nullable = false)
    private Integer headcount = 1;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private boolean active = true;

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
