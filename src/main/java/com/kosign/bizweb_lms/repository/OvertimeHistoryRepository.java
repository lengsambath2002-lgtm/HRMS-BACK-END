package com.kosign.bizweb_lms.repository;

import com.kosign.bizweb_lms.model.OvertimeHistory;
import com.kosign.bizweb_lms.model.request.Overtime;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OvertimeHistoryRepository extends JpaRepository<OvertimeHistory, Long> {
    List<OvertimeHistory> findByOvertimeRequest(Overtime overtimeRequest);
}



