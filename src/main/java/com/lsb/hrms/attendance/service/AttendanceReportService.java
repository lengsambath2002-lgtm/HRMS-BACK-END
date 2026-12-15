package com.lsb.hrms.attendance.service;

import com.lsb.hrms.attendance.dto.AttendanceDailySummaryDto;
import com.lsb.hrms.attendance.dto.AttendanceDailySummaryDtoInjection;
import com.lsb.hrms.attendance.dto.AttendanceLedgerDto;
import com.lsb.hrms.attendance.dto.AttendanceLedgerProjection;
import com.lsb.hrms.attendance.dto.AttendancePenaltyProjection;
import com.lsb.hrms.attendance.dto.AttendanceSettingHourDto;
import com.lsb.hrms.attendance.dto.UserAttendanceDto;
import com.lsb.hrms.attendance.dto.UserAttendanceInjection;
import com.lsb.hrms.attendance.dto.UserAttendancePresentResponseDto;
import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.attendance.model.AttendanceScan;
import com.lsb.hrms.attendance.model.ScanStatus;
import com.lsb.hrms.attendance.repository.AttendanceRepository;
import com.lsb.hrms.calendar.model.Public_Holiday;
import com.lsb.hrms.calendar.repository.PublicHolidayRespository;
import com.lsb.hrms.device.model.DeviceStatus;
import com.lsb.hrms.device.repository.DeviceManagementRepository;
import com.lsb.hrms.employee.dto.UserDto;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.ManageUseRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.leave.repository.LeaveRepository;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.overtime.repository.OverTimeRequestRepository;
import com.lsb.hrms.schedule.model.HourSet;
import com.lsb.hrms.schedule.repository.HourSetRepository;
import com.lsb.hrms.common.exception.ForbiddenException;
import com.lsb.hrms.common.exception.InternalServerErrorException;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import com.lsb.hrms.checkin.model.LocationRequest;
import com.lsb.hrms.overtime.model.Overtime;
import com.lsb.hrms.employee.service.ManageUserSevice;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.schedule.service.WorkHourSetService;
import com.lsb.hrms.common.util.GeoUtils;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import java.sql.Date;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Read-only attendance reports: today's summary, team lists, ledgers and penalties. */
@Service
@RequiredArgsConstructor
public class AttendanceReportService {

    private final AttendanceRepository attendanceRepository;
    private final AttendancePenaltyService attendancePenaltyService;
    private final UserService userService;
    private final ManageUseRepository manageUseRepository;
    private final com.lsb.hrms.common.tenant.CurrentCompany currentCompany;

    public List<AttendanceDailySummaryDto> listUserByTypeOfTotalAttendanceByOrganization(LocalDate startDate, LocalDate endDate, String loginId, String filter) {
        List<AttendanceDailySummaryDtoInjection> attendanceDailySummaryDtoInjections = attendanceRepository.findByUserOrganizationAndDateBetweenWithScansAndDepartmentWhereUserId(
                startDate,
                endDate,
                currentCompany.id(),
                loginId,
                filter
        );
        return attendanceDailySummaryDtoInjections.stream()
                .map(p -> new AttendanceDailySummaryDto(
                        p.getId(),
                        p.getDate(),
                        p.getLoginId(),
                        p.getInternalId(),
                        p.getDepartmentName(),
                        p.getFullName(),
                        p.getStartWorkTime(),
                        p.getEndWorkTime(),
                        p.getCheckin(),
                        p.getCheckout(),
                        p.getLateIn(),
                        p.getMissIn(),
                        p.getEarlyOut(),
                        p.getMissOut(),
                        p.getLateTime(),
                        p.getEarlyOutTime(),
                        p.getExpDay().trim(),
                        p.getReason().trim(),
                        p.getDayName().trim(),
                        p.getDayOfWeek().trim(),
                        p.getHolidays().trim()
                )).toList();
    }

    /**
     * Get attendance by logged-in user for the date range with late and missed check-in counts (based on startDate–endDate).
     */
    public UserAttendancePresentResponseDto getAttendanceByUserPresent(LocalDate startDate, LocalDate endDate, String filter) {
        User user = userService.getLoggedInUser();
        if (startDate.isAfter(endDate)) {
            throw new InternalServerErrorException("Start date must be after endDate");
        }

        List<UserAttendanceInjection> userAttendanceInjectionList = attendanceRepository.findByDateBetweenWithScansAndDepartmentWhereUserId(startDate, endDate, com.lsb.hrms.common.tenant.CompanySettings.orgOf(user), user.getLoginId(), filter);
        if (userAttendanceInjectionList == null || userAttendanceInjectionList.isEmpty()) {
            return new UserAttendancePresentResponseDto(Collections.emptyList(), 0, 0);
        }

        List<UserAttendanceDto> list = userAttendanceInjectionList.stream()
                .map(p -> new UserAttendanceDto(
                        p.getDate(),
                        p.getLoginId(),
                        p.getInternalId(),
                        p.getStartWorkTime(),
                        p.getEndWorkTime(),
                        p.getCheckin(),
                        p.getCheckout(),
                        p.getLateIn(),
                        p.getMissIn(),
                        p.getEarlyOut(),
                        p.getMissOut(),
                        p.getLateTime(),
                        p.getEarlyOutTime(),
                        p.getExpDay().trim(),
                        p.getReason().trim(),
                        p.getDayName().trim(),
                        p.getDayOfWeek().trim(),
                        p.getHolidays().trim()
                )).toList();

        int lateCount = list.stream().mapToInt(d -> d.getLateIn() != null ? d.getLateIn() : 0).sum();
        int missedInCount = list.stream().mapToInt(d -> d.getMissIn() != null ? d.getMissIn() : 0).sum();
        int missedOutCount = list.stream().mapToInt(d -> d.getMissOut() != null ? d.getMissOut() : 0).sum();
        int missedCount = missedInCount + missedOutCount;

        return new UserAttendancePresentResponseDto(list, lateCount, missedCount);
    }

    /**
     * Get attendance records for the logged-in user in the date range (without late/missed totals).
     * Use  for response including lateCount and missedCount.
     */
    public List<UserAttendanceDto> getFirstAndLastScansByUsers(LocalDate startDate, LocalDate endDate) {
        return getAttendanceByUserPresent(startDate, endDate, null).getAttendance();
    }

    public List<AttendanceLedgerDto> listAttendanceLedgerByOrganization(
            LocalDate startDate,
            LocalDate endDate,
            String dvsn_CD,
            List<String> loginId
    ) {

        User user = userService.getLoggedInUser();
        if (startDate.isAfter(endDate)) {
            throw new InternalServerErrorException("Start date must be after endDate");
        }

        List<Long> managerIds = manageUseRepository.findManagerIdsByUserId(user.getId());
        if (user.getRoles().contains(Role.HR_ADMIN)) {

            // Get attendance data with scans for the date range
            List<AttendanceLedgerProjection> dtoList = attendanceRepository.findByUserOrganizationAndDateBetweenWithScansAndDepartmentByHR(startDate, endDate, currentCompany.id(), dvsn_CD, loginId);
            return dtoList.stream()
                    .map(p -> new AttendanceLedgerDto(
                            p.getLoginId(),
                            p.getInternalId(),
                            p.getDepartmentName(),
                            p.getFullName(),
                            p.getProfilePhoto(),
                            p.getTotLate1_5(),
                            p.getTotLateTime1_5(),
                            p.getTotLate5_15(),
                            p.getTotLateTime5_15(),
                            p.getTotLate15_60(),
                            p.getTotLateTime15_60(),
                            p.getTotLateInRank60Over(),
                            p.getTotLateTime60Over(),
                            p.getTotMissIn(),
                            p.getTotEarlyOut1_5(),
                            p.getTotEarlyOutTime1_5(),
                            p.getTotEarlyOut5_15(),
                            p.getTotEarlyOutTime5_15(),
                            p.getTotEarlyOut15_60(),
                            p.getTotEarlyOutTime15_60(),
                            p.getTotEarlyOutOver_60(),
                            p.getTotEarlyOutTimeOver_60(),
                            p.getTotEarlyOut(),
                            p.getTotMissOut(),
                            p.getTotEarlyOutTime(),
                            p.getTotPenalty()
                    )).toList();
        } else if (user.getRoles().contains(Role.MANAGER_ADMIN)) {

            List<AttendanceLedgerProjection> dtoList = attendanceRepository.findByUserOrganizationAndDateBetweenWithScansAndDepartmentByMG(startDate, endDate, currentCompany.id(), user.getDepartment().getId());
            return dtoList.stream()
                    .map(p -> new AttendanceLedgerDto(
                            p.getLoginId(),
                            p.getInternalId(),
                            p.getDepartmentName(),
                            p.getFullName(),
                            p.getProfilePhoto(),
                            p.getTotLate1_5(),
                            p.getTotLateTime1_5(),
                            p.getTotLate5_15(),
                            p.getTotLateTime5_15(),
                            p.getTotLate15_60(),
                            p.getTotLateTime15_60(),
                            p.getTotLateInRank60Over(),
                            p.getTotLateTime60Over(),
                            p.getTotMissIn(),
                            p.getTotEarlyOut1_5(),
                            p.getTotEarlyOutTime1_5(),
                            p.getTotEarlyOut5_15(),
                            p.getTotEarlyOutTime5_15(),
                            p.getTotEarlyOut15_60(),
                            p.getTotEarlyOutTime15_60(),
                            p.getTotEarlyOutOver_60(),
                            p.getTotEarlyOutTimeOver_60(),
                            p.getTotEarlyOut(),
                            p.getTotMissOut(),
                            p.getTotEarlyOutTime(),
                            p.getTotPenalty()
                    )).toList();
        } else {
            throw new ForbiddenException("You do not have permission to view this resource");
        }
    }

    public List<AttendancePenaltyProjection> getAttendancePenalty(
            LocalDate startDate, LocalDate endDate) {
        User me = userService.getLoggedInUser();
        // follows the company's attendance rules (off / warn / deduct, rates, grace period)
        return attendancePenaltyService.forEmployee(
                com.lsb.hrms.common.tenant.CompanySettings.orgOf(me), me.getLoginId(), startDate, endDate);
    }
}
