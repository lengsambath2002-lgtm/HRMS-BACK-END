package com.lsb.hrms.org.repository;

import com.lsb.hrms.org.model.CareerGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CareerGradeRepository extends JpaRepository<CareerGrade, Long> {
    List<CareerGrade> findByOrgIdOrderByTrackAscRankAsc(String orgId);
    Optional<CareerGrade> findByIdAndOrgId(Long id, String orgId);
    boolean existsByOrgIdAndCodeIgnoreCase(String orgId, String code);
    boolean existsByOrgId(String orgId);
}
