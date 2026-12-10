package com.kosign.bizweb_lms.model.policy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One rule value a company changed from the default (e.g. leave.sickMinDays = 2). */
@Entity
@Table(name = "company_rule", uniqueConstraints = @UniqueConstraint(name = "uk_company_rule", columnNames = {"org_id", "rule_key"}))
@Getter
@Setter
@NoArgsConstructor
public class CompanyRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "org_id", nullable = false, length = 64)
    private String orgId;

    @Column(name = "rule_key", nullable = false, length = 60)
    private String key;

    @Column(name = "rule_value", columnDefinition = "TEXT")
    private String value;
}
