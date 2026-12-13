package com.kosign.bizweb_lms.attendance.service;

import com.kosign.bizweb_lms.attendance.dto.AttendanceDailySummaryDto;
import com.kosign.bizweb_lms.attendance.dto.AttendanceDailySummaryDtoInjection;
import com.kosign.bizweb_lms.attendance.dto.AttendanceLedgerDto;
import com.kosign.bizweb_lms.attendance.dto.AttendanceLedgerProjection;
import com.kosign.bizweb_lms.attendance.dto.AttendancePenaltyProjection;
import com.kosign.bizweb_lms.attendance.dto.AttendanceSettingHourDto;
import com.kosign.bizweb_lms.attendance.dto.CurrentAttendanceDto;
import com.kosign.bizweb_lms.attendance.dto.UserAttendanceDto;
import com.kosign.bizweb_lms.attendance.dto.UserAttendanceInjection;
import com.kosign.bizweb_lms.attendance.dto.UserAttendancePresentResponseDto;
import com.kosign.bizweb_lms.attendance.model.Attendance;
import com.kosign.bizweb_lms.attendance.model.AttendanceScan;
import com.kosign.bizweb_lms.attendance.model.ScanStatus;
import com.kosign.bizweb_lms.attendance.repository.AttendanceRepository;
import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.calendar.repository.PublicHolidayRespository;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import com.kosign.bizweb_lms.device.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.ManageUseRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveRepository;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.overtime.repository.OverTimeRequestRepository;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;
import com.kosign.bizweb_lms.common.exception.ForbiddenException;
import com.kosign.bizweb_lms.common.exception.InternalServerErrorException;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.checkin.model.LocationRequest;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.employee.service.ManageUserSevice;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.schedule.service.WorkHourSetService;
import com.kosign.bizweb_lms.common.util.GeoUtils;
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
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;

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

    public CurrentAttendanceDto getAttendanceSummaryForToday() {
        User user = userService.getLoggedInUser();
        Organization organization = user.getOrganization();
        LocalDate today = LocalDate.now();

        long presentCount = attendanceRepository.countPresentByOrganizationAndDate(organization, today);

        long absentCount = attendanceRepository.countAbsentByOrganizationAndDate(organization, today);

        CurrentAttendanceDto response = new CurrentAttendanceDto();
        response.setCurrent_present_count(presentCount);
        response.setCurrent_absent_count(absentCount);

        return response;
    }

    /**
     * Get attendance by logged-in user for the date range with late and missed check-in counts (based on startDate–endDate).
     */
    public UserAttendancePresentResponseDto getAttendanceByUserPresent(LocalDate startDate, LocalDate endDate, String filter) {
        User user = userService.getLoggedInUser();
        if (startDate.isAfter(endDate)) {
            throw new InternalServerErrorException("Start date must be after endDate");
        }

        List<UserAttendanceInjection> userAttendanceInjectionList = attendanceRepository.findByDateBetweenWithScansAndDepartmentWhereUserId(startDate, endDate, com.kosign.bizweb_lms.common.tenant.CompanySettings.orgOf(user), user.getLoginId(), filter);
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

    public List<AttendanceDailySummaryDto> listAttendanceOriginal(
            LocalDate startDate,
            LocalDate endDate,
            List<String> loginId,
            String dvsn_CD,
            String filter
    ){
        User user = userService.getLoggedInUser();
        if (user.getRoles().contains(Role.HR_ADMIN)) {
            List<AttendanceDailySummaryDtoInjection> attendanceDailySummaryDtoInjectionsHR = attendanceRepository.findByDateBetweenWithMultiSelectWhereUserIds(
                    startDate,
                    endDate,
                    currentCompany.id(),
                    loginId,
                    dvsn_CD,
                    filter
            );
            return attendanceDailySummaryDtoInjectionsHR.stream()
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
        } else if (user.getRoles().contains(Role.MANAGER_ADMIN)) {
            List<AttendanceDailySummaryDtoInjection> attendanceDailySummaryDtoInjectionsMG = attendanceRepository.findByDateBetweenWithMultiSelectAndDepartmentWhereUserIds(
                    startDate,
                    endDate,
                    currentCompany.id(),
                    user.getDepartment().getId(),
                    loginId,
                    filter
            );
            return attendanceDailySummaryDtoInjectionsMG.stream()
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
        }else {
            throw new ForbiddenException("You do not have permission to view this resource");
        }
    }

    public List<AttendancePenaltyProjection> getAttendancePenalty(
            LocalDate startDate, LocalDate endDate) {
        User me = userService.getLoggedInUser();
        // follows the company's attendance rules (off / warn / deduct, rates, grace period)
        return attendancePenaltyService.forEmployee(
                com.kosign.bizweb_lms.common.tenant.CompanySettings.orgOf(me), me.getLoginId(), startDate, endDate);
    }
}
