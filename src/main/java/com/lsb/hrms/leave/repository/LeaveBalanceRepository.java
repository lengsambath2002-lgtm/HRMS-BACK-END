package com.lsb.hrms.leave.repository;

import com.lsb.hrms.leave.model.LeaveBalance;
import com.lsb.hrms.leave.model.LeaveType;
import com.lsb.hrms.employee.model.User;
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

    List<LeaveBalance> findByUserAndYear(User user, int year);

    Optional<LeaveBalance> findByUserAndLeaveTypeAndYear(User user, LeaveType leaveType, int year);

    @Query(value = "SELECT * from leave_balance where user_id =:id",nativeQuery = true)
    List<LeaveBalance> findByUserId(Long id);

    /** Balances of one company's employees for a year. */
    List<LeaveBalance> findByYearAndUser_Organization_Id(Integer year, String orgId);

    java.util.Optional<LeaveBalance> findFirstByYearAndUser_Organization_IdAndValidUntilNotNull(Integer year, String orgId);
}
