package com.kosign.bizweb_lms.policy.repository;

import com.kosign.bizweb_lms.policy.model.CompanyPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyPolicyRepository extends JpaRepository<CompanyPolicy, Long> {
    List<CompanyPolicy> findByOrgIdOrderByCategoryAscTitleAsc(String orgId);
    Optional<CompanyPolicy> findByIdAndOrgId(Long id, String orgId);
}
