package com.kosign.bizweb_lms.repository.org;

import com.kosign.bizweb_lms.model.org.JobPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface JobPositionRepository extends JpaRepository<JobPosition, Long> {
    List<JobPosition> findByOrgIdOrderByTitleAsc(String orgId);
    List<JobPosition> findByOrgIdAndUnitId(String orgId, Long unitId);
    Optional<JobPosition> findByIdAndOrgId(Long id, String orgId);
    boolean existsByOrgIdAndCodeIgnoreCase(String orgId, String code);
    long countByOrgIdAndUnitId(String orgId, Long unitId);
    long countByOrgIdAndJobLevelId(String orgId, Long jobLevelId);
    long countByOrgIdAndCareerGradeId(String orgId, Long careerGradeId);
    long countByOrgIdAndReportsToPositionId(String orgId, Long positionId);
}
