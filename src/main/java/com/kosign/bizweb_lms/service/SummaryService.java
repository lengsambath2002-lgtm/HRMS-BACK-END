//package com.kosign.bizweb_lms.service;
//
//import com.kosign.bizweb_lms.dto.SummaryDTO;
//import lombok.RequiredArgsConstructor;
//import org.springframework.stereotype.Service;
//
//
//@Service
//@RequiredArgsConstructor
//public class SummaryService {
//    private final UserService userService;
//    private final LeaveBalanceService leaveBalanceService;
//    private final OverTimeRequestService overTimeRequestService;
//
//    public SummaryDTO getSummaryByUser() {
//        SummaryDTO summaryDTOList = new SummaryDTO();
//        summaryDTOList.setLeaveBalances(leaveBalanceService.getLeaveStatus());
//        summaryDTOList.setOvertimeUsedCount(overTimeRequestService.countOvertimeRequestByUser());
//        summaryDTOList.setTotalOverTimePerMonth(40);
//
//        return summaryDTOList;
//    }
//}
