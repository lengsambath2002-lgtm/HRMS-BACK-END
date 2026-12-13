package com.kosign.bizweb_lms.org.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** A job level of a company (Board, Executive, ..., Intern). Lower rank = more senior. */
@Getter
@Setter
@Entity
@Table(name = "org_job_level",
        uniqueConstraints = @UniqueConstraint(name = "uk_job_level_org_code", columnNames = {"org_id", "code"}),
        indexes = @Index(name = "ix_job_level_org", columnList = "org_id"))
public class JobLevel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    /** Order of seniority: 1 is the most senior. */
    @Column(name = "sort_rank", nullable = false)
    private Integer rank;

    /** True for levels that manage people (Director, Department Manager, Supervisor...). */
    @Column(nullable = false)
    private boolean managerial;

    @Column(nullable = false)
    private boolean active = true;
}
