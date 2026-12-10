package com.kosign.bizweb_lms.repository.org;

import com.kosign.bizweb_lms.model.org.ApprovalDelegation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ApprovalDelegationRepository extends JpaRepository<ApprovalDelegation, Long> {
    List<ApprovalDelegation> findByOrgIdOrderByStartDateDesc(String orgId);
    List<ApprovalDelegation> findByOrgIdAndDelegatorIdAndActiveTrue(String orgId, Long delegatorId);
    Optional<ApprovalDelegation> findByIdAndOrgId(Long id, String orgId);
}
