package com.kosign.bizweb_lms.employee.repository;

import com.kosign.bizweb_lms.employee.model.ProfileChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProfileChangeRequestRepository extends JpaRepository<ProfileChangeRequest, Long> {

    List<ProfileChangeRequest> findByUser_IdOrderByCreatedAtDesc(Long userId);

    List<ProfileChangeRequest> findByUser_IdAndFieldAndStatus(Long userId, String field, ProfileChangeRequest.Status status);

    @Query("SELECT p FROM ProfileChangeRequest p JOIN FETCH p.user u WHERE u.organization.id = :orgId "
            + "AND (:status IS NULL OR p.status = :status) ORDER BY p.createdAt DESC")
    List<ProfileChangeRequest> findForCompany(@Param("orgId") String orgId,
                                              @Param("status") ProfileChangeRequest.Status status);

    long countByUser_Organization_IdAndStatus(String orgId, ProfileChangeRequest.Status status);
}
