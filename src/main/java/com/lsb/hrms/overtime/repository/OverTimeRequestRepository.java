package com.lsb.hrms.overtime.repository;

import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.overtime.model.Overtime;
import com.lsb.hrms.overtime.model.OverTimeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface OverTimeRequestRepository extends JpaRepository<Overtime, Long> {

        @Query("SELECT DISTINCT o FROM Overtime o JOIN FETCH o.user WHERE o.id IN :ids")
        List<Overtime> findAllByIdWithUser(@Param("ids") List<Long> ids);

        @Query("SELECT DISTINCT o FROM Overtime o LEFT JOIN FETCH o.approver WHERE o.id IN :ids")
        List<Overtime> initializeApprovers(@Param("ids") List<Long> ids);

        @Query("SELECT DISTINCT o FROM Overtime o LEFT JOIN FETCH o.managerApprovals WHERE o.id IN :ids")
        List<Overtime> initializeManagerApprovals(@Param("ids") List<Long> ids);

        List<Overtime> findByUser(User user);

        Optional<Overtime> findByIdAndApprover_LoginId(Long id, String loginId);

        List<Overtime> findByApprover_LoginId(String loginId);

        /** Requests where this user (by ID, unique across companies) is an approver, limited to one company. */
        @Query("SELECT DISTINCT o FROM Overtime o JOIN o.approver a WHERE a.id = :approverId AND o.user.organization.id = :orgId")
        List<Overtime> findByApproverIdAndCompany(@Param("approverId") Long approverId, @Param("orgId") String orgId);

        @Query("SELECT DISTINCT o FROM Overtime o JOIN o.approver a WHERE a.loginId = :loginId AND o.user.organization.id = :orgId")
        List<Overtime> findByApproverLoginIdAndCompany(@Param("loginId") String loginId, @Param("orgId") String orgId);

        Optional<Overtime> findByIdAndUser_Id(Long overtimeRequestId, Long userId);

        // @Query("SELECT o FROM Overtime o WHERE o.overtimeDate BETWEEN :startDate AND
        // :endDate AND o.user.activeStatus = 'Y'")
        @Query(value = """
                            SELECT o.*
                                FROM overtime o
                                JOIN users u ON o.user_id = u.id
                                JOIN department d ON u.department_id  = d.id
                                WHERE o.overtime_date between  :startDate AND :endDate
                                  AND u.active_status = 'Y'
                                  AND u.organization_id = :orgId
                                  AND (
                                            :DEPARTMENT_CODE IS NULL
                                                OR :DEPARTMENT_CODE = ''
                                                OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                                            )
                                ORDER BY
                                    CASE o.status
                                        WHEN 3 THEN 1
                                        WHEN 0 THEN 2
                                        WHEN 2 THEN 3
                                        WHEN 1 THEN 4
                                        ELSE 5
                                    END ASC,
                                    o.request_date DESC
                        """,
                countQuery = """
                            SELECT COUNT(o.id)
                                FROM overtime o
                                JOIN users u ON o.user_id = u.id
                                JOIN department d ON u.department_id = d.id
                                WHERE o.overtime_date BETWEEN :startDate AND :endDate
                                  AND u.active_status = 'Y'
                                  AND u.organization_id = :orgId
                                  AND (
                                            :DEPARTMENT_CODE IS NULL
                                                OR :DEPARTMENT_CODE = ''
                                                OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                                            )
                        """,
                nativeQuery = true)
        Page<Overtime> findAllByRequestDateBetween(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("DEPARTMENT_CODE") String dvsn_CD,
                        @Param("orgId") String orgId,
                        Pageable pageable);

        @Query(value = """
                            SELECT o.*
                                FROM overtime o
                                JOIN users u ON o.user_id = u.id
                                JOIN department d ON u.department_id  = d.id
                                WHERE o.overtime_date between  :startDate AND :endDate
                                  AND u.active_status = 'Y'
                                  AND u.organization_id = :orgId
                                  AND (
                                            :DEPARTMENT_CODE IS NULL
                                                OR :DEPARTMENT_CODE = ''
                                                OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                                            )
                        """, nativeQuery = true)
        List<Overtime> findAllOvertimeInTimeframe(
                        @Param("DEPARTMENT_CODE") String dvsn_CD,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("orgId") String orgId);

        @Query(value = """
                        SELECT o.* FROM overtime o
                        WHERE o.user_id = :#{#user.id}
                        AND o.overtime_date BETWEEN :startDate AND :endDate
                        AND EXISTS (SELECT 1 FROM users u WHERE u.id = o.user_id AND u.active_status = 'Y')
                        ORDER BY
                            CASE o.status
                                WHEN 3 THEN 1
                                WHEN 0 THEN 2
                                WHEN 2 THEN 3
                                WHEN 1 THEN 4
                                ELSE 5
                            END ASC,
                            o.request_date DESC
                        """, nativeQuery = true)
        Page<Overtime> findByUserAndRequestDateBetween(
                        @Param("user") User user,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        @Query("SELECT o FROM Overtime o WHERE o.user = :user AND o.overtimeDate = :overtimeDate AND o.status <> :status AND o.status <> com.lsb.hrms.overtime.model.OverTimeStatus.CANCELLED")
        Optional<Overtime> findByUserAndOvertimeDateAndStatusNot(
                        @Param("user") User user,
                        @Param("overtimeDate") LocalDate overtimeDate,
                        @Param("status") OverTimeStatus status);

        @Query("SELECT o FROM Overtime o WHERE o.user = :user AND o.overtimeDate = :overtimeDate AND o.status <> :status AND o.status <> com.lsb.hrms.overtime.model.OverTimeStatus.CANCELLED AND o.id <> :currentOverTimeId")
        Optional<Overtime> findByUserAndOvertimeDateAndStatusNotCurrentUser(
                        @Param("user") User user,
                        @Param("currentOverTimeId") Long currentOverTimeId,
                        @Param("overtimeDate") LocalDate overtimeDate,
                        @Param("status") OverTimeStatus status);

        @Query("SELECT o FROM Overtime o WHERE o.user = :user AND o.overtimeDate BETWEEN :startDate AND :endDate ORDER BY o.overtimeDate DESC")
        List<Overtime> findAllByUserAndRequestDateBetween(
                        @Param("user") User user,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate);

        @Query(value = "SELECT count(*) FROM overtime e WHERE e.user_id = :id and e.status=1 and  e.overtime_date between :firstDayOfMonth and :lastDayOfMonth", nativeQuery = true)
        int countOTApprovedStatus(Long id, LocalDate firstDayOfMonth, LocalDate lastDayOfMonth);

        @Query(value = "SELECT count(*) FROM overtime e WHERE e.user_id = :id and e.status=1 and  e.request_date between :firstDayOfMonth and :lastDayOfMonth", nativeQuery = true)
        int countOTApprovedStatusByRequestDate(Long id, LocalDate firstDayOfMonth, LocalDate lastDayOfMonth);

        @Query(value = "SELECT SUM(EXTRACT(EPOCH FROM (e.end_time - e.start_time)) / 60) " +
                        "FROM overtime e " +
                        "WHERE e.user_id = :id " +
                        "AND e.status = 1 " +
                        "AND e.overtime_date BETWEEN :firstDayOfMonth AND :lastDayOfMonth", nativeQuery = true)
        Integer countOTApprovedDuration(Long id, LocalDate firstDayOfMonth, LocalDate lastDayOfMonth);

        @Query("SELECT o FROM Overtime o WHERE o.user.department.name IN :departmentNames AND o.overtimeDate BETWEEN :startDate AND :endDate AND o.user.organization.id = :orgId")
        Page<Overtime> findOvertimeRequestByDepartmentNameIn(
                        @Param("departmentNames") List<String> departmentNames,
                        @Param("orgId") String orgId,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        @Query("SELECT o FROM Overtime o JOIN ManageUser m ON o.user.id = m.user.id WHERE m.manager.id = :managerId AND o.overtimeDate BETWEEN :startDate AND :endDate")
        Page<Overtime> findOvertimeRequestByManagerId(@Param("managerId") Long managerId,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        // @Query("SELECT o FROM Overtime o JOIN ManageUser m ON o.user.id = m.user.id "
        // +
        // "WHERE m.manager.id = :managerId AND o.overtimeDate BETWEEN :startDate AND
        // :endDate")
        // List<Overtime> findOvertimeRequestByManagerId1(@Param("managerId") Long
        // managerId,@Param("startDate") LocalDate startDate,
        // @Param("endDate") LocalDate endDate,
        // Pageable pageable);
        //
        // @Query(value = """
        // SELECT CASE WHEN COUNT(oma) > 0 THEN true ELSE false END
        // FROM overtime_manager_approvals oma
        // JOIN overtime_request m ON m.id = oma.overtime_id
        // WHERE oma.manager_id = :managerId AND m.id = :overtimeId""",nativeQuery =
        // true)
        // boolean existsByOverTimeIdAndManagerId(@Param("overtimeId") Long overtimeId,
        // @Param("managerId") Long managerId);

        @Query("SELECT o FROM Overtime o WHERE o.user.department=:department AND  o.overtimeDate BETWEEN :startDate AND :endDate ORDER BY o.overtimeDate DESC")
        List<Overtime> findAllByDepartmentAndRequestDateBetween(@Param("department") Department department,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate);

        @Query("SELECT o FROM Overtime o WHERE o.user.organization=:organization AND  o.overtimeDate BETWEEN :startDate AND :endDate ORDER BY o.overtimeDate DESC")
        List<Overtime> findAllByOrganizationAndOvertimeDateBetween(@Param("organization") Organization organization,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate);

        @Query("SELECT o FROM Overtime o JOIN ManageUser m ON o.user.id = m.user.id WHERE m.manager.id = :managerId AND o.overtimeDate BETWEEN :startDate AND :endDate")
        List<Overtime> findAllOvertimeRequestByManagerId(@Param("managerId") Long managerId,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate);
        // @Query("SELECT o.user.id FROM Overtime o WHERE o.overtimeDate = :date AND
        // o.user.organization.id = :organizationId")
        // List<Long> findEmployeeIdsByDateAndOrganization(@Param("date") LocalDate
        // date, @Param("organizationId") String organizationId);
        //
        // boolean existsByUserIdAndOvertimeDate(Long userId, LocalDate date);

        @Query("SELECT o FROM Overtime o " +
                        "JOIN ManageUser m ON o.user.id = m.user.id " +
                        "WHERE m.manager.id = :managerId " +
                        "AND o.overtimeDate " +
                        "BETWEEN :startDate " +
                        "AND :endDate " +
                        "AND m.enabled = true")
        List<Overtime> findOvertimeRequestByManagerId1(@Param("managerId") Long managerId,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        @Query(value = """
                        SELECT CASE WHEN COUNT(oma) > 0 THEN true ELSE false END
                        FROM overtime_manager_approvals oma
                        JOIN overtime m ON m.id = oma.overtime_id
                        WHERE oma.manager_id = :managerId AND m.id = :overtimeId""", nativeQuery = true)
        boolean existsByOverTimeIdAndManagerId(@Param("overtimeId") Long overtimeId,
                        @Param("managerId") Long managerId);

        @Transactional
        @Modifying(clearAutomatically = true)
        @Query(value = "CALL pro_update_overtime_status(" +
                        ":otStatus, " +
                        "ARRAY[:otIds]::BIGINT[], " +
                        ":approverId, " +
                        ":login_id, " +
                        ":isHR);", nativeQuery = true)
        void updateOvertimeStatus(
                        @Param("otStatus") String otStatus,
                        @Param("otIds") Long[] otIds,
                        @Param("approverId") Long approverId,
                        @Param("login_id") String loginId,
                        @Param("isHR") boolean isHR);

        @Query(value = " SELECT COUNT(um.manager_id)::BIGINT" +
                        "    FROM users u" +
                        "    JOIN user_manager um ON u.id = um.user_id" +
                        "    WHERE u.id IN (SELECT user_id FROM overtime WHERE id = :overtime_id);", nativeQuery = true)
        int getNumberOfManager(@Param("overtime_id") long overtimeId);

        @Query(value = "SELECT COUNT(manager_id)::BIGINT " +
                        "FROM overtime_manager_approvals " +
                        "WHERE overtime_id = :ot_id and status = 1; ", nativeQuery = true)
        int getManagerApproved(@Param("ot_id") long otId);

        /**
         * Overtime requests HR still has to act on (REQUEST or PENDING) in the range, other people's
         * only: the same rows GET /team/overtime-requests counts in total_count for HR.
         */
        @Query("SELECT COUNT(o) FROM Overtime o JOIN o.user u JOIN u.department d "
                        + "WHERE o.overtimeDate BETWEEN :startDate AND :endDate AND u.activeStatus = 'Y' "
                        + "AND u.organization.id = :orgId AND o.status IN :statuses AND u.id <> :excludeUserId")
        long countOpenForHr(@Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("orgId") String orgId,
                        @Param("statuses") List<OverTimeStatus> statuses,
                        @Param("excludeUserId") Long excludeUserId);

        /** Open requests (given statuses) in the range where this user is an approver, within one company. */
        @Query("SELECT DISTINCT o FROM Overtime o JOIN o.approver a "
                        + "WHERE a.id = :approverId AND o.user.organization.id = :orgId AND o.status IN :statuses "
                        + "AND o.overtimeDate BETWEEN :startDate AND :endDate")
        List<Overtime> findOpenForApprover(@Param("approverId") Long approverId,
                        @Param("orgId") String orgId,
                        @Param("statuses") List<OverTimeStatus> statuses,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate);
}
