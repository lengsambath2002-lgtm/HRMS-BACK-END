package com.kosign.bizweb_lms.summary.service;

import com.kosign.bizweb_lms.summary.dto.SummaryDTO;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.attendance.repository.AttendanceRepository;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.service.LeaveBalanceService;
import com.kosign.bizweb_lms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Year;

@Service
@RequiredArgsConstructor
public class SummaryService {
    private final UserService userService;
    private final LeaveBalanceService leaveBalanceService;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;


    public SummaryDTO getSummaryByUser() {
        return getSummaryByUser(Year.now().getValue());
    }

    /**
     * Get employee summary for the given year.
     * Leave balances and attendance count are scoped to the specified year.
     *
     * @param year the year to get summary for (e.g. 2026)
     * @return SummaryDTO with leave balances for the year and attendance count for that year
     */
    public SummaryDTO getSummaryByUser(int year) {
        SummaryDTO summaryDTOList = new SummaryDTO();
        User user = userService.getLoggedInUser();
        LocalDate firstDayOfYear = LocalDate.of(year, 1, 1);
        LocalDate lastDayOfYear = LocalDate.of(year, 12, 31);

        summaryDTOList.setLeaveBalances(leaveBalanceService.getLeaveStatus(year));

        // attendanceCount: number of attendance records (days) for the given year
        int attendanceCount = (int) attendanceRepository.countByUserAndDateBetween(user, firstDayOfYear, lastDayOfYear);
        summaryDTOList.setAttendanceCount(attendanceCount);

        // Overtime information is available via separate endpoint: GET /summary/overtime_balance
        // Announcements are available via separate endpoint: GET /summary/announcements
        return summaryDTOList;
    }

}
