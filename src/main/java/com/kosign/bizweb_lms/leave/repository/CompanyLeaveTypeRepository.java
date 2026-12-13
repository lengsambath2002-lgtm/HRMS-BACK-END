package com.kosign.bizweb_lms.leave.repository;

import com.kosign.bizweb_lms.leave.model.CompanyLeaveType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompanyLeaveTypeRepository extends JpaRepository<CompanyLeaveType, Long> {
    List<CompanyLeaveType> findByOrgId(String orgId);
    Optional<CompanyLeaveType> findByOrgIdAndLeaveTypeId(String orgId, String leaveTypeId);
}
