package com.kosign.bizweb_lms.repository.org;

import com.kosign.bizweb_lms.model.org.EmployeeAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EmployeeAssignmentRepository extends JpaRepository<EmployeeAssignment, Long> {

    List<EmployeeAssignment> findByOrgIdAndUserIdOrderByStartDateDescIdDesc(String orgId, Long userId);

    Optional<EmployeeAssignment> findByIdAndOrgId(Long id, String orgId);

    /** Assignments in effect on a day (end date null or not before the day). */
    @Query("SELECT a FROM EmployeeAssignment a WHERE a.orgId = :orgId AND a.userId = :userId "
            + "AND a.startDate <= :day AND (a.endDate IS NULL OR a.endDate >= :day) ORDER BY a.primary DESC, a.id DESC")
    List<EmployeeAssignment> findCurrent(@Param("orgId") String orgId, @Param("userId") Long userId, @Param("day") LocalDate day);

    @Query("SELECT a FROM EmployeeAssignment a WHERE a.orgId = :orgId "
            + "AND a.startDate <= :day AND (a.endDate IS NULL OR a.endDate >= :day)")
    List<EmployeeAssignment> findAllCurrent(@Param("orgId") String orgId, @Param("day") LocalDate day);

    /** Open-ended or future rows (to end them when a new primary starts). */
    @Query("SELECT a FROM EmployeeAssignment a WHERE a.orgId = :orgId AND a.userId = :userId AND a.primary = true "
            + "AND (a.endDate IS NULL OR a.endDate >= :day)")
    List<EmployeeAssignment> findOpenPrimary(@Param("orgId") String orgId, @Param("userId") Long userId, @Param("day") LocalDate day);

    @Query("SELECT COUNT(a) FROM EmployeeAssignment a WHERE a.orgId = :orgId AND a.positionId = :positionId "
            + "AND a.startDate <= :day AND (a.endDate IS NULL OR a.endDate >= :day)")
    long countHolders(@Param("orgId") String orgId, @Param("positionId") Long positionId, @Param("day") LocalDate day);

    @Query("SELECT a FROM EmployeeAssignment a WHERE a.orgId = :orgId ORDER BY a.createdAt DESC, a.id DESC")
    List<EmployeeAssignment> findRecent(@Param("orgId") String orgId, org.springframework.data.domain.Pageable page);

    boolean existsByOrgIdAndUserId(String orgId, Long userId);
}
