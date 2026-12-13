package com.kosign.bizweb_lms.calendar.repository;

import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Public holidays are per company: always pass the company's id (organization.id). */
@Repository
public interface PublicHolidayRespository extends JpaRepository<Public_Holiday, Long> {

    /** A company's public holidays, ordered by date (yyyy-MM-dd). */
    List<Public_Holiday> findByOrgIdOrderByDateAsc(String orgId);

    /** A company's public holidays between two dates inclusive (yyyy-MM-dd). */
    @Query("SELECT p FROM Public_Holiday p WHERE p.orgId = :orgId AND p.date BETWEEN :startDate AND :endDate ORDER BY p.date ASC")
    List<Public_Holiday> findForCompanyBetween(@Param("orgId") String orgId,
                                               @Param("startDate") String startDate,
                                               @Param("endDate") String endDate);

    /** Deletes a company's public holidays of one year. */
    @Modifying
    @Query("DELETE FROM Public_Holiday p WHERE p.orgId = :orgId AND p.date LIKE CONCAT(:yearPrefix, '%')")
    int deleteForCompanyYear(@Param("orgId") String orgId, @Param("yearPrefix") String yearPrefix);

    List<Public_Holiday> findByOrgIdIsNull();
}
