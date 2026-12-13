package com.kosign.bizweb_lms.schedule.repository;

import com.kosign.bizweb_lms.schedule.model.MonthWorkingDays;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Working days per month are per company: always pass the company's id. */
@Repository
public interface MonthWorkingDaysRepository extends JpaRepository<MonthWorkingDays, Long> {
    Optional<MonthWorkingDays> findByOrgIdAndYearAndMonth(String orgId, Integer year, Integer month);
    List<MonthWorkingDays> findByOrgIdAndYearOrderByMonthAsc(String orgId, Integer year);
    List<MonthWorkingDays> findByOrgIdOrderByYearDescMonthDesc(String orgId);
    List<MonthWorkingDays> findByOrgIdIsNull();
}
