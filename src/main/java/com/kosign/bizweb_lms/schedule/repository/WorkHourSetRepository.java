package com.kosign.bizweb_lms.schedule.repository;

import com.kosign.bizweb_lms.schedule.model.WorkHourSet;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Work schedules (work types) are per company. */
@Repository
public interface WorkHourSetRepository extends JpaRepository<WorkHourSet, Long> {

    @Query("SELECT DISTINCT w FROM WorkHourSet w LEFT JOIN FETCH w.hourSets WHERE w.orgId = :orgId ORDER BY w.id")
    List<WorkHourSet> findAllWithHourSets(@Param("orgId") String orgId);

    /** First kind with this base; a company may now have several kinds per base. */
    Optional<WorkHourSet> findFirstByOrgIdAndWorkTypeOrderByIdAsc(String orgId, WorkType workType);
    List<WorkHourSet> findByOrgIdOrderByIdAsc(String orgId);

    Optional<WorkHourSet> findByIdAndOrgId(Long id, String orgId);

    boolean existsByOrgIdAndWorkTypeAndIdNot(String orgId, WorkType workType, Long id);

    List<WorkHourSet> findByOrgIdIsNull();
}
