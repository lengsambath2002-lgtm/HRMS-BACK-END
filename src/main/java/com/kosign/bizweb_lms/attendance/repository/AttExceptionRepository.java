package com.kosign.bizweb_lms.attendance.repository;

import com.kosign.bizweb_lms.attendance.model.AttException;
import com.kosign.bizweb_lms.employee.model.User;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttExceptionRepository extends JpaRepository<AttException, Long> {
  Optional<AttException> findByUserIdAndStartDateAndEndDateAndReason(Long userId,
                                                                     LocalDate startDate,
                                                                     LocalDate endDate,
                                                                     String reason);

  AttException findByUserId(Long userId);

  void deleteByUserIdAndStartDateAndEndDate(Long user_id, LocalDate startDate, LocalDate endDate);

  @Modifying
  @Transactional
  @Query("DELETE FROM AttException ae WHERE ae.user = :user")
  void deleteByUserId(User user);

  List<AttException> findByUser(User user);

  /** All exceptions of one company, newest first. */
  List<AttException> findByUser_Organization_IdOrderByStartDateDescIdDesc(String orgId);
}
