package com.lsb.hrms.leave.repository;

import com.lsb.hrms.leave.model.Leave;
import com.lsb.hrms.leave.model.LeaveHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeaveHistoryRepository extends JpaRepository<LeaveHistory, Long> {

    List<LeaveHistory> findByLeaveOrderByModificationTimestampDesc(Leave leave);
}
