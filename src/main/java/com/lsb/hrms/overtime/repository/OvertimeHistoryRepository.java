package com.lsb.hrms.overtime.repository;

import com.lsb.hrms.overtime.model.OvertimeHistory;
import com.lsb.hrms.overtime.model.Overtime;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OvertimeHistoryRepository extends JpaRepository<OvertimeHistory, Long> {
    List<OvertimeHistory> findByOvertimeRequest(Overtime overtimeRequest);
}



