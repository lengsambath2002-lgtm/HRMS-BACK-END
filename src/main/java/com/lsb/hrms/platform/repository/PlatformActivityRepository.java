package com.lsb.hrms.platform.repository;

import com.lsb.hrms.platform.model.PlatformActivity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlatformActivityRepository extends JpaRepository<PlatformActivity, Long> {
    List<PlatformActivity> findByOrgIdOrderByCreatedAtDescIdDesc(String orgId, Pageable page);

    List<PlatformActivity> findAllByOrderByCreatedAtDescIdDesc(Pageable page);
}
