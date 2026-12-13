package com.kosign.bizweb_lms.employee.repository;

import com.kosign.bizweb_lms.employee.model.CompanyRole;
import com.kosign.bizweb_lms.employee.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompanyRoleRepository extends JpaRepository<CompanyRole, Long> {

    List<CompanyRole> findByOrgIdOrderBySystemDescIdAsc(String orgId);

    boolean existsByOrgIdAndNameIgnoreCase(String orgId, String name);

    Optional<CompanyRole> findFirstByOrgIdAndBaseRoleAndSystemTrue(String orgId, Role baseRole);

    boolean existsByOrgId(String orgId);
}
