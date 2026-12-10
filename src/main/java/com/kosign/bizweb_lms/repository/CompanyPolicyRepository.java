package com.kosign.bizweb_lms.repository;

import com.kosign.bizweb_lms.model.policy.CompanyPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyPolicyRepository extends JpaRepository<CompanyPolicy, Long> {
    List<CompanyPolicy> findByOrgIdOrderByCategoryAscTitleAsc(String orgId);
    Optional<CompanyPolicy> findByIdAndOrgId(Long id, String orgId);
}
