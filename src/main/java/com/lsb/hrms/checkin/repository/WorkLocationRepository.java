package com.lsb.hrms.checkin.repository;

import com.lsb.hrms.checkin.model.WorkLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WorkLocationRepository extends JpaRepository<WorkLocation, Long> {
    List<WorkLocation> findByOrgIdOrderByIdAsc(String orgId);
    Optional<WorkLocation> findByIdAndOrgId(Long id, String orgId);
}
