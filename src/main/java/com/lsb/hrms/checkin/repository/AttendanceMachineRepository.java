package com.lsb.hrms.checkin.repository;

import com.lsb.hrms.checkin.model.AttendanceMachine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttendanceMachineRepository extends JpaRepository<AttendanceMachine, Long> {
    List<AttendanceMachine> findByOrgIdOrderByIdAsc(String orgId);
    Optional<AttendanceMachine> findByIdAndOrgId(Long id, String orgId);
    Optional<AttendanceMachine> findByKeyHash(String keyHash);
}
