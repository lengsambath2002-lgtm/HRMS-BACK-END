package com.kosign.bizweb_lms.schedule.repository;

import com.kosign.bizweb_lms.schedule.model.HourSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Work hours are per company. */
@Repository
public interface HourSetRepository extends JpaRepository<HourSet, Long> {
    List<HourSet> findByOrgIdOrderByIdAsc(String orgId);
    Optional<HourSet> findByIdAndOrgId(Long id, String orgId);
    List<HourSet> findByOrgIdIsNull();
}
