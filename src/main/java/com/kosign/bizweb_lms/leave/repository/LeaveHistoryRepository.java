package com.kosign.bizweb_lms.leave.repository;

import com.kosign.bizweb_lms.leave.model.Leave;
import com.kosign.bizweb_lms.leave.model.LeaveHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeaveHistoryRepository extends JpaRepository<LeaveHistory, Long> {

    List<LeaveHistory> findByLeaveOrderByModificationTimestampDesc(Leave leave);
}
