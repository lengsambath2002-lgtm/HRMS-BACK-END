package com.kosign.bizweb_lms.overtime.model;

import com.kosign.bizweb_lms.employee.model.User;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "overtime_balance", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"user_id", "year", "month"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "login_id", nullable = false, length = 100)
    private String loginId;

    @Column(name = "job_type", nullable = false, length = 20)
    private String jobType;

    @Column(name = "year", nullable = false)
    private Integer year;

    @Column(name = "month", nullable = false)
    private Integer month;

    /** Monthly limit in hours (starts from the job type limit; HR can change it). */
    @Column(name = "monthly_limit_hours", nullable = false)
    private Double monthlyLimitHours;

    /** First day of the month's period HR generated (null = the 1st of the month). */
    @Column(name = "valid_from")
    private java.time.LocalDate validFrom;

    /** Last day overtime can be requested against this record (null = the last day of the month). */
    @Column(name = "valid_until")
    private java.time.LocalDate validUntil;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
