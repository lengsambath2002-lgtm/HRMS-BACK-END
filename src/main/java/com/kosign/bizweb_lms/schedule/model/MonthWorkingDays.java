package com.kosign.bizweb_lms.schedule.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "month_working_days", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"org_id", "year", "month"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MonthWorkingDays {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer year;

    @Column(nullable = false)
    private Integer month;

    /** Number of working days in the month (used for salary/overtime calculations). */
    @Column(name = "working_days", nullable = false)
    private Integer workingDays;
    /** Company this row belongs to (organization.id). */
    @Column(name = "org_id", length = 64)
    private String orgId;
}
