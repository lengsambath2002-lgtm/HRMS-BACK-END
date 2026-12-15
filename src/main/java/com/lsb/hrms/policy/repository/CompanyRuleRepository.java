package com.lsb.hrms.policy.repository;

import com.lsb.hrms.policy.model.CompanyRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyRuleRepository extends JpaRepository<CompanyRule, Long> {
    List<CompanyRule> findByOrgId(String orgId);
    Optional<CompanyRule> findByOrgIdAndKey(String orgId, String key);
}
