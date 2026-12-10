package com.kosign.bizweb_lms.repository;

import com.kosign.bizweb_lms.model.OvertimeBalance;
import com.kosign.bizweb_lms.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OvertimeBalanceRepository extends JpaRepository<OvertimeBalance, Long> {

    Optional<OvertimeBalance> findByUserAndYearAndMonth(User user, int year, int month);

    Optional<OvertimeBalance> findByUser_IdAndYearAndMonth(Long userId, int year, int month);

    List<OvertimeBalance> findByUserAndYear(User user, int year);

    List<OvertimeBalance> findByBizplayIdAndYearAndMonth(String bizplayId, int year, int month);

    List<OvertimeBalance> findByBizplayIdAndYear(String bizplayId, int year);

    boolean existsByUserAndYearAndMonth(User user, int year, int month);

    List<OvertimeBalance> findByYearAndMonth(int year, int month);

    List<OvertimeBalance> findByYear(int year);
}
