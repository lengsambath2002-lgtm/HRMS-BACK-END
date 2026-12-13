package com.kosign.bizweb_lms.policy.repository;

import com.kosign.bizweb_lms.policy.model.CompanyRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyRuleRepository extends JpaRepository<CompanyRule, Long> {
    List<CompanyRule> findByOrgId(String orgId);
    Optional<CompanyRule> findByOrgIdAndKey(String orgId, String key);
}
