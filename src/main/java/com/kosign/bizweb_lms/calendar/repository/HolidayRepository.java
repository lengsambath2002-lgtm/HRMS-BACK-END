package com.kosign.bizweb_lms.calendar.repository;

import com.kosign.bizweb_lms.calendar.model.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Repository
public interface HolidayRepository extends JpaRepository<Holiday,Long> {
    String findByDate(String date);

    @Query("""
    SELECT h FROM Holiday h
    WHERE h.date BETWEEN :startDate AND :endDate order by h.date ASC
""")
    List<Holiday> findBetweenStartDateAndEndDate(
            @Param("startDate") String startDate,
            @Param("endDate") String endDate
    );

//    List<Holiday> findByYear(int year);
//
//    boolean existsByYear(int currentYear);
//
//    List<Holiday> findAllByYear(int year);
}
