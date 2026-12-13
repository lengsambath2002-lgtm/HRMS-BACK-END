package com.kosign.bizweb_lms.leave.repository;

import com.kosign.bizweb_lms.leave.model.LeaveBalance;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.employee.model.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, Long> {
    long countByLeaveType_Id(String leaveTypeId);

    List<LeaveBalance> findByUser(User user);

    List<LeaveBalance> findByUserAndYear(User user, int year);

    Optional<LeaveBalance> findByUserAndLeaveTypeAndYear(User user, LeaveType leaveType, int year);

    @Query(value = """
            WITH SubordinateLeave AS (\
            SELECT u.id as user_id, u.full_name, u.internal_id, u.position, u.hired_date, lb.leave_type_id, lb.balance_day as entitle, \
            SUM(CASE WHEN l.status = 'ACCEPTED' AND EXTRACT(YEAR FROM l.start_date) = EXTRACT(YEAR FROM CAST(:filter_date AS DATE))::INT AND l.leave_type_id = lb.leave_type_id THEN l.work_day_fraction ELSE 0 END) as taken, \
            lb.balance_day - SUM(CASE WHEN l.status = 'ACCEPTED' AND EXTRACT(YEAR FROM l.start_date) = EXTRACT(YEAR FROM CAST(:filter_date AS DATE))::INT AND l.leave_type_id = lb.leave_type_id THEN l.work_day_fraction ELSE 0 END) as available \
            FROM leave l \
            RIGHT JOIN users u ON l.user_id = u.id \
            JOIN leave_balance lb ON u.id = lb.user_id \
            JOIN department d ON u.department_id  = d.id \
            WHERE (
                                :DEPARTMENT_CODE IS NULL
                                    OR :DEPARTMENT_CODE = ''
                                    OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                            ) \
            AND u.active_status = 'Y' \
            AND u.organization_id = :orgId \
            AND lb.year = EXTRACT(YEAR FROM CAST(:filter_date AS DATE))::INT \
            AND u.id <> :logged_in_user_id \
            GROUP BY u.id, u.full_name,u.internal_id, u.position, lb.leave_type_id, lb.balance_day \
            ORDER BY u.internal_id ) \
            SELECT user_id, full_name,internal_id, position, hired_date, \
            JSON_AGG(JSON_BUILD_OBJECT(\
                        'leave_type_id', leave_type_id, \
                        'entitle', entitle, \
                        'taken', taken, \
                        'available', available ) \
                ) as leave_balance_summary \
            FROM SubordinateLeave \
            GROUP BY user_id, full_name, internal_id, position, hired_date \
            ORDER BY internal_id\s""", nativeQuery = true)
    List<Object[]> findAllLeaveBalanceDetail(
            @Param("DEPARTMENT_CODE")String dvsn_CD,
            @Param("logged_in_user_id") Long loggedInUserId,
            @Param("filter_date") LocalDate filter_date,
            @Param("orgId") String orgId,
            Pageable pageable
    );

    @Query(value = "SELECT * from leave_balance where user_id =:id",nativeQuery = true)
    List<LeaveBalance> findByUserId(Long id);

    /** Balances of one company's employees for a year. */
    List<LeaveBalance> findByYearAndUser_Organization_Id(Integer year, String orgId);

    java.util.Optional<LeaveBalance> findFirstByYearAndUser_Organization_IdAndValidUntilNotNull(Integer year, String orgId);
}
