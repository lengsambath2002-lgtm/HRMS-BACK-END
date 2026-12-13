package com.kosign.bizweb_lms.overtime.repository;

import com.kosign.bizweb_lms.overtime.model.OvertimeBalance;
import com.kosign.bizweb_lms.employee.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OvertimeBalanceRepository extends JpaRepository<OvertimeBalance, Long> {

    Optional<OvertimeBalance> findByUserAndYearAndMonth(User user, int year, int month);

    Optional<OvertimeBalance> findByUser_IdAndYearAndMonth(Long userId, int year, int month);

    List<OvertimeBalance> findByUserAndYear(User user, int year);

    List<OvertimeBalance> findByLoginIdAndYearAndMonth(String loginId, int year, int month);

    List<OvertimeBalance> findByLoginIdAndYear(String loginId, int year);

    boolean existsByUserAndYearAndMonth(User user, int year, int month);

    List<OvertimeBalance> findByYearAndMonth(int year, int month);

    List<OvertimeBalance> findByYear(int year);

    List<OvertimeBalance> findByYearAndMonthAndUser_Organization_Id(int year, int month, String orgId);
    boolean existsByYearAndMonthAndUser_Organization_Id(int year, int month, String orgId);
}
