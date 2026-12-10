package com.kosign.bizweb_lms.model.policy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A company policy document HR writes and publishes for every employee to read (content is Markdown). */
@Entity
@Table(name = "company_policy", indexes = @Index(name = "ix_company_policy_org", columnList = "org_id"))
@Getter
@Setter
@NoArgsConstructor
public class CompanyPolicy {

    public static final String DRAFT = "DRAFT", PUBLISHED = "PUBLISHED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(nullable = false, length = 150)
    private String title;

    /** Free text grouping, e.g. "Leave", "Working time", "Conduct". */
    @Column(length = 60)
    private String category;

    @Column(length = 300)
    private String summary;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 12)
    private String status = DRAFT;

    @Column(name = "effective_date")
    private LocalDate effectiveDate;

    /** Goes up each time a changed policy is published. */
    @Column(nullable = false)
    private int version = 0;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;
}
