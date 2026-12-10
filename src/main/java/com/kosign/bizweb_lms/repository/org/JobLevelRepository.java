package com.kosign.bizweb_lms.repository.org;

import com.kosign.bizweb_lms.model.org.JobLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface JobLevelRepository extends JpaRepository<JobLevel, Long> {
    List<JobLevel> findByOrgIdOrderByRankAsc(String orgId);
    Optional<JobLevel> findByIdAndOrgId(Long id, String orgId);
    boolean existsByOrgIdAndCodeIgnoreCase(String orgId, String code);
    boolean existsByOrgId(String orgId);
}
