package com.kosign.bizweb_lms.model.overtime;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * A kind of job in a company (e.g. "Software engineer", "Driver") with its overtime rules.
 * People and overtime balances refer to it by code; SW and NON_SW are the codes every company starts with.
 */
@Getter
@Setter
@Entity
@Table(name = "company_job_type", uniqueConstraints = @UniqueConstraint(name = "ux_company_job_type", columnNames = {"org_id", "code"}))
public class CompanyJobType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    /** Overtime hours a person of this type may work in a month. */
    @Column(name = "monthly_limit_hours", nullable = false)
    private Double monthlyLimitHours;

    /** Longest overtime on a weekend or holiday, in hours. */
    @Column(name = "weekend_max_hours", nullable = false)
    private Integer weekendMaxHours;

    /** New employees get this type. */
    @Column(name = "is_default", nullable = false)
    private boolean defaultType;

    @Column(name = "sort_order")
    private Integer sortOrder;
}
