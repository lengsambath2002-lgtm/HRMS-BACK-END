package com.kosign.bizweb_lms.leave.service;

import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;

import java.util.Arrays;
import java.util.List;

@Order(1)
//@Component
@RequiredArgsConstructor
public class LeaveTypeInitializer {
    private final LeaveTypeRepository leaveTypeRepository;

    @PostConstruct
    public void initializeLeaveTypes() {
        List<LeaveType> leaveTypes = Arrays.asList(new LeaveType("ANNUAL_LEAVE", "Annual Leave", 18.0,
                        "Annual leave"),
                new LeaveType("SICK_LEAVE", "Sick Leave", 7.0,
                        "Sick leave (Sick 3 days up with a certificate from the hospital)"),
                new LeaveType("SPECIAL_LEAVE", "Special Leave", 7.0,
                        "Special leave: deduct from AL first (Married, wife gives birth, immediate family passed away)"),
                new LeaveType("MATERNITY_LEAVE", "Maternity Leave", 0.0, "90 days, given when needed (not a yearly balance)"),
                new LeaveType("WORK_RELATED_LEAVE", "Work Related Leave",0.0, "")
        );

        leaveTypes.forEach(leaveType -> {
            LeaveType existingLeaveType = leaveTypeRepository.findById(leaveType.getId()).orElse(null);
            if (existingLeaveType == null) {
                leaveTypeRepository.save(leaveType);
            } else {
                existingLeaveType.setName(leaveType.getName());
                existingLeaveType.setDescription(leaveType.getDescription());
                existingLeaveType.setDefaultBalanceDay(leaveType.getDefaultBalanceDay());
                leaveTypeRepository.save(existingLeaveType);
            }
        });
    }
}