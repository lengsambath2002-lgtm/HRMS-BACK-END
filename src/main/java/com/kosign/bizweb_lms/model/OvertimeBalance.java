package com.kosign.bizweb_lms.model;

import com.kosign.bizweb_lms.model.status.JobType;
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

    @Column(name = "bizplay_id", nullable = false, length = 100)
    private String bizplayId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_type", nullable = false, length = 20)
    private JobType jobType;

    @Column(name = "year", nullable = false)
    private Integer year;

    @Column(name = "month", nullable = false)
    private Integer month;

    /** Monthly limit in hours (e.g. 12 for NON_SW, 40 for SW). */
    @Column(name = "monthly_limit_hours", nullable = false)
    private Double monthlyLimitHours;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
