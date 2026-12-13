package com.kosign.bizweb_lms.overtime.repository;

import com.kosign.bizweb_lms.overtime.model.OvertimeHistory;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OvertimeHistoryRepository extends JpaRepository<OvertimeHistory, Long> {
    List<OvertimeHistory> findByOvertimeRequest(Overtime overtimeRequest);
}



