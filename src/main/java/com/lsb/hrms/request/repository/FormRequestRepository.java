package com.lsb.hrms.request.repository;

import com.lsb.hrms.request.model.FormRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FormRequestRepository extends JpaRepository<FormRequest, Long> {

    Optional<FormRequest> findByIdAndOrgId(Long id, String orgId);

    List<FormRequest> findByOrgIdAndUser_IdOrderBySubmittedAtDesc(String orgId, Long userId, Pageable page);

    /** The whole company (HR), newest first. */
    List<FormRequest> findByOrgIdAndStatusInOrderBySubmittedAtDesc(String orgId, Collection<FormRequest.Status> statuses, Pageable page);

    /** Requests where this person is one of the approvers, newest first. */
    @Query("select distinct r from FormRequest r join r.steps s where r.orgId = :orgId and s.approver.id = :userId "
            + "and r.status in :statuses order by r.submittedAt desc")
    List<FormRequest> findForApprover(@Param("orgId") String orgId, @Param("userId") Long userId,
                                      @Param("statuses") Collection<FormRequest.Status> statuses, Pageable page);

    /** Open requests of the company (for counting whose turn it is). */
    @Query("select r from FormRequest r where r.orgId = :orgId and r.status in ('PENDING', 'IN_APPROVAL')")
    List<FormRequest> findOpen(@Param("orgId") String orgId);
}
