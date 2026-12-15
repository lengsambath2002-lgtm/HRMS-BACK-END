package com.lsb.hrms.leave.repository;

import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.leave.model.Leave;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.schedule.model.WorkShift;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveRepository extends JpaRepository<Leave, Long> {
    long countByLeaveType_Id(String leaveTypeId);


    @Query("SELECT DISTINCT l FROM Leave l JOIN FETCH l.user JOIN FETCH l.leaveType WHERE l.id IN :ids")
    List<Leave> findAllByIdWithUserAndLeaveType(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT l FROM Leave l LEFT JOIN FETCH l.approver WHERE l.id IN :ids")
    List<Leave> initializeApprovers(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT l FROM Leave l LEFT JOIN FETCH l.managerApprovals WHERE l.id IN :ids")
    List<Leave> initializeManagerApprovals(@Param("ids") List<Long> ids);

    List<Leave> findByApprover_LoginId(String loginId);

    /** Leaves where this user (by id; login ids repeat across companies) is an approver, within one company. */
    List<Leave> findByApprover_IdAndUser_Organization_Id(Long approverId, String orgId);

    @Query(value = """

                SELECT l.*
                FROM leave l
                JOIN users u ON l.user_id = u.id
                JOIN department d ON u.department_id  = d.id
                WHERE l.start_date <= :endDate
                  AND l.end_date >= :startDate
                  AND u.active_status = 'Y'
                  AND u.organization_id = :orgId
                  AND (
                        :DEPARTMENT_CODE IS NULL
                            OR :DEPARTMENT_CODE = ''
                            OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                        )
                ORDER BY
                    CASE l.status
                        WHEN 'REQUEST' THEN 1
                        WHEN 'PENDING' THEN 2
                        WHEN 'REJECTED' THEN 3
                        WHEN 'ACCEPTED' THEN 4
                        ELSE 5
                    END ASC,
                    l.applied_date DESC
            """, nativeQuery = true)
    Page<Leave> findAllByRequestDateBetween(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("DEPARTMENT_CODE") String dvsn_CD,
            @Param("orgId") String orgId,
            Pageable pageable);

    Optional<Leave> findByIdAndApprover_LoginId(Long id, String loginId);

    @Query("SELECT SUM(l.workDayFraction) FROM Leave l WHERE l.status = :status and l.user = :user")
    Double sumWorkDayFractionByStatusAndUser(@Param("status") LeaveStatus status, @Param("user") User user);

    @Query("SELECT l.leaveType, sum (l.workDayFraction) FROM Leave l where l.status = :status and l.user = :user and EXTRACT(YEAR FROM l.startDate) = :year GROUP BY l.leaveType")
    List<Object[]> sumDayFractionByStatusAndUserGroupByLeaveType(@Param("status") LeaveStatus leaveStatus,
            @Param("user") User user, @Param("year") int year);

    /** Days taken per employee and leave type in a year, for a whole company in one query: [userId, leaveTypeId, days]. */
    @Query("SELECT l.user.id, l.leaveType.id, SUM(l.workDayFraction) FROM Leave l WHERE l.status = :status"
            + " AND l.user.organization.id = :orgId AND EXTRACT(YEAR FROM l.startDate) = :year GROUP BY l.user.id, l.leaveType.id")
    List<Object[]> sumDayFractionByStatusAndOrgGroupByUserAndLeaveType(@Param("status") LeaveStatus status,
            @Param("orgId") String orgId, @Param("year") int year);

    /** Days in an employee's requests with these statuses in a year, per leave type id: [leaveTypeId, days]. */
    @Query("SELECT l.leaveType.id, SUM(l.workDayFraction) FROM Leave l WHERE l.user = :user AND l.status IN :statuses"
            + " AND EXTRACT(YEAR FROM l.startDate) = :year GROUP BY l.leaveType.id")
    List<Object[]> sumDayFractionByUserAndStatusesGroupByLeaveType(@Param("user") User user,
            @Param("statuses") java.util.Collection<LeaveStatus> statuses, @Param("year") int year);

    Optional<Leave> findByIdAndUser_Id(Long leavId, Long userId);

    @Query(value = """
            SELECT l.* FROM leave l
            WHERE l.user_id = :#{#user.id}
            AND l.start_date <= :endDate
            AND l.end_date >= :startDate
            AND EXISTS (SELECT 1 FROM users u WHERE u.id = l.user_id AND u.active_status = 'Y')
            ORDER BY
                CASE l.status
                    WHEN 'REQUEST' THEN 1
                    WHEN 'PENDING' THEN 2
                    WHEN 'REJECTED' THEN 3
                    WHEN 'ACCEPTED' THEN 4
                    ELSE 5
                END ASC,
                l.applied_date DESC
            """, nativeQuery = true)
    Page<Leave> findByUserAndRequestDateBetween(@Param("user") User user, @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate, Pageable pageable);

    List<Leave> findByUserAndStartDateLessThanEqualAndEndDateGreaterThanEqual(User user, LocalDate startDate,
            LocalDate endDate);

    List<Leave> findByUser_Organization_IdAndStartDateLessThanEqualAndEndDateGreaterThanEqual(String orgId,
            LocalDate startDate, LocalDate endDate);

    @Query("SELECT l FROM Leave l WHERE l.user.department = :department " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<Leave> findByDepartmentAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            @Param("department") Department department,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT l FROM Leave l WHERE l.user.department.name IN :departmentNames " +
            "AND l.user.organization.id = :orgId " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<Leave> findAllByDepartmentAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            @Param("orgId") String orgId,
            @Param("departmentNames") List<String> departmentNames,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT l FROM Leave l WHERE l.user.organization = :organization " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<Leave> findByOrganizationAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(l) FROM Leave l WHERE l.leaveType.id = 'ANNUAL_LEAVE' AND l.user.organization.id = :orgId")
    long countAnnualLeaveRequests(@Param("orgId") String orgId);

    @Query("SELECT COUNT(l) FROM Leave l WHERE l.leaveType.id = 'SICK_LEAVE' AND l.user.organization.id = :orgId")
    long countSickLeaveRequests(@Param("orgId") String orgId);

    @Query("SELECT COUNT(l) FROM Leave l WHERE l.leaveType.id = 'SPECIAL_LEAVE' AND l.user.organization.id = :orgId")
    long countSpecialLeaveRequests(@Param("orgId") String orgId);

    @Query("SELECT l FROM Leave l WHERE l.user.department.name IN :departmentNames AND l.user.organization.id = :orgId")
    List<Leave> findLeaveByDepartmentNameIn(@Param("departmentNames") List<String> departmentNames,
            @Param("orgId") String orgId);

    // Manager-based queries below are naturally scoped: a manager only manages users of the same company.
    @Query("SELECT l FROM Leave l JOIN ManageUser m ON l.user.id = m.user.id WHERE m.manager.id = :managerId AND l.startDate <= :endDate AND l.endDate >= :startDate")
    Page<Leave> findLeaveByManagerId(@Param("managerId") Long managerId, @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate, Pageable pageable);

    @Query("SELECT COUNT(l) > 0 FROM Leave l WHERE l.user.id = :userId " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate " +
            "AND (l.startShift = :startShift OR l.endShift = :endShift) AND l.status <> :status AND l.status <> com.lsb.hrms.leave.model.LeaveStatus.CANCELLED")
    boolean existsByUserIdAndDateRangeAndOverlappingShifts(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("startShift") WorkShift startShift,
            @Param("endShift") WorkShift endShift,
            @Param("status") LeaveStatus status
    );

    @Query("SELECT COUNT(l) > 0 FROM Leave l WHERE l.user.id = :userId AND l.startDate <= :date AND l.endDate >= :date AND "
            +
            "(l.startShift = :startShift OR l.endShift = :endShift) AND l.status <> :status AND l.status <> com.lsb.hrms.leave.model.LeaveStatus.CANCELLED")
    boolean existsByUserIdAndDateAndOverlappingShifts(
            @Param("userId") Long userId,
            @Param("date") LocalDate date,
            @Param("startShift") WorkShift startShift,
            @Param("endShift") WorkShift endShift,
            @Param("status") LeaveStatus status

    );

    @Query("SELECT COUNT(l) > 0 FROM Leave l WHERE l.user.id = :userId AND l.id <> :currentLeaveId AND " +
            "l.startDate <= :date AND l.endDate >= :date AND " +
            "(l.startShift = :startShift OR l.endShift = :endShift) AND l.status <> :status AND l.status <> com.lsb.hrms.leave.model.LeaveStatus.CANCELLED")
    boolean existsByUserIdAndDateAndOverlappingShiftsExcludingCurrent(
            @Param("userId") Long userId,
            @Param("currentLeaveId") Long currentLeaveId,
            @Param("date") LocalDate date,
            @Param("startShift") WorkShift startShift,
            @Param("endShift") WorkShift endShift,
            @Param("status") LeaveStatus status);

    @Query("SELECT l FROM Leave l " +
            "JOIN ManageUser m " +
            "ON l.user.id = m.user.id " +
            "WHERE m.manager.id = :managerId " +
            "AND l.startDate <= :endDate " +
            "AND l.endDate >= :startDate " +
            "AND m.enabled = true")
    List<Leave> findAllLeaveByManagerId(@Param("managerId") Long managerId, @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT l FROM Leave l " +
            "JOIN ManageUser m ON l.user.id = m.user.id " +
            "WHERE m.manager.id = :managerId " +
            "AND m.enabled = true " +
            "AND l.startDate <= :endDate " +
            "AND l.endDate >= :startDate " +
            "ORDER BY l.startDate DESC")
    Page<Leave> findLeaveByManagerId1(@Param("managerId") Long managerId, @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate, Pageable pageable);

    @Query(value = "SELECT CASE WHEN COUNT(lma) > 0 THEN true ELSE false END " +
            "FROM leave_manager_approvals lma " +
            "JOIN leave m ON m.id = lma.leave_id " +
            "WHERE lma.manager_id = :managerId AND m.id = :leaveId", nativeQuery = true)
    boolean existsByLeaveIdAndManagerId(@Param("leaveId") Long leaveId, @Param("managerId") Long managerId);

    @Query(value = """
            SELECT l.*
            FROM leave l
            JOIN users u ON l.user_id = u.id
            JOIN department d ON u.department_id  = d.id
            WHERE (
                    :DEPARTMENT_CODE IS NULL
                        OR :DEPARTMENT_CODE = ''
                        OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                )
            AND l.start_date <= :endDate AND l.end_date >= :startDate AND u.active_status = 'Y'
            AND u.organization_id = :orgId
            ORDER BY l.start_date ASC
            """, nativeQuery = true)
    List<Leave> findAllLeaveInTimeframe(
            @Param("DEPARTMENT_CODE") String dvsn_CD,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("orgId") String orgId);

    @Query(value = " SELECT COUNT(um.manager_id)::BIGINT" +
            "    FROM users u" +
            "    JOIN user_manager um ON u.id = um.user_id" +
            "    WHERE u.id IN (SELECT user_id FROM leave WHERE id = :leave_id);", nativeQuery = true)
    int getNumberOfManager(@Param("leave_id") long leaveId);

    @Query(value = "SELECT COUNT(manager_approved)::BIGINT " +
            "FROM leave_manager_approved " +
            "WHERE leave_id = :leave_id; ", nativeQuery = true)
    int getManagerApproved(@Param("leave_id") long leaveId);

    /**
     * Leave requests HR still has to act on (REQUEST or PENDING) overlapping the range, other
     * people's only: the same rows GET /team/leave-requests counts in total_count for HR.
     */
    @Query("SELECT COUNT(l) FROM Leave l JOIN l.user u JOIN u.department d "
            + "WHERE l.startDate <= :endDate AND l.endDate >= :startDate AND u.activeStatus = 'Y' "
            + "AND u.organization.id = :orgId AND l.status IN :statuses AND u.id <> :excludeUserId")
    long countOpenForHr(@Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("orgId") String orgId,
                        @Param("statuses") List<LeaveStatus> statuses,
                        @Param("excludeUserId") Long excludeUserId);

    /** Open requests (given statuses) overlapping the range where this user is an approver, within one company. */
    @Query("SELECT l FROM Leave l JOIN l.approver a "
            + "WHERE a.id = :approverId AND l.user.organization.id = :orgId AND l.status IN :statuses "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<Leave> findOpenForApprover(@Param("approverId") Long approverId,
                                    @Param("orgId") String orgId,
                                    @Param("statuses") List<LeaveStatus> statuses,
                                    @Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);
}
