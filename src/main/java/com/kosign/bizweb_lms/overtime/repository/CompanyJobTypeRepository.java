package com.kosign.bizweb_lms.overtime.repository;

import com.kosign.bizweb_lms.overtime.model.CompanyJobType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyJobTypeRepository extends JpaRepository<CompanyJobType, Long> {
    List<CompanyJobType> findByOrgIdOrderBySortOrderAscIdAsc(String orgId);
    Optional<CompanyJobType> findByOrgIdAndCode(String orgId, String code);
    Optional<CompanyJobType> findByIdAndOrgId(Long id, String orgId);
}
