package com.lsb.hrms.org.repository;

import com.lsb.hrms.org.model.ApprovalWorkflow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ApprovalWorkflowRepository extends JpaRepository<ApprovalWorkflow, Long> {
    List<ApprovalWorkflow> findByOrgIdOrderByRequestTypeAscIdAsc(String orgId);
    List<ApprovalWorkflow> findByOrgIdAndRequestTypeAndActiveTrue(String orgId, ApprovalWorkflow.RequestType type);
    Optional<ApprovalWorkflow> findByIdAndOrgId(Long id, String orgId);
}
