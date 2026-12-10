package com.kosign.bizweb_lms.repository.calendar;

import com.kosign.bizweb_lms.model.calendar.CalendarEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CalendarEventRepository extends JpaRepository<CalendarEvent, Long> {

    /** The company's events that overlap the period. */
    @Query("select e from CalendarEvent e where e.orgId = :orgId and e.startAt < :to and e.endAt > :from order by e.startAt")
    List<CalendarEvent> overlapping(@Param("orgId") String orgId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    Optional<CalendarEvent> findByIdAndOrgId(Long id, String orgId);
}
