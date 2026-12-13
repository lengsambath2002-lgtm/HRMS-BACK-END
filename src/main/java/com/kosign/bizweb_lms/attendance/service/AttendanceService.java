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

@Service
@RequiredArgsConstructor
public class AttendanceService {
    private final AttendanceRepository attendanceRepository;
    private final UserService userService;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final HourSetRepository hourSetRepository;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.common.tenant.CompanySettings companySettings;

    @Transactional
    public Attendance updateAttendanceById(long attendanceId, AttendanceSettingHourDto dto) throws Exception {
        User user = userService.getLoggedInUser();

        if (!user.getRoles().contains(Role.HR_ADMIN)) {
            throw new ForbiddenException("Only HR_ADMIN can update attendance");
        }

        Attendance attendance = attendanceRepository.findById(attendanceId)
                .filter(a -> currentCompany.owns(a.getUser()))
                .orElseThrow(() -> new NotFoundExceptionClass("Attendance not found"));

        if (dto.getHourSetId() != null) {
            HourSet hourSet = hourSetRepository.findByIdAndOrgId(dto.getHourSetId(), currentCompany.id())
                    .orElseThrow(() -> new NotFoundExceptionClass("HourSet not found"));
            attendance.setHourSet(hourSet); // set the relation
        } else {
            throw new InternalServerErrorException("hourSetId must not be null");
        }

        // ✅ update scans directly on managed collection
        if (dto.getScanTimeIn() != null) {
            attendance.getScans().stream()
                    .filter(s -> s.getScanStatus() == ScanStatus.CHECK_IN)
                    .min(Comparator.comparing(AttendanceScan::getScanTime)) // earliest check-in
                    .ifPresentOrElse(
                            scan -> scan.setScanTime(dto.getScanTimeIn().withNano(0)),
                            () -> attendance.addScan(dto.getScanTimeIn().withNano(0),ScanStatus.CHECK_IN)
                    );
        }

        if (dto.getScanTimeOut() != null) {
            attendance.getScans().stream()
                    .filter(s -> s.getScanStatus() == ScanStatus.CHECK_OUT)
                    .max(Comparator.comparing(AttendanceScan::getScanTime)) // latest check-out
                    .ifPresentOrElse(
                            scan -> scan.setScanTime(dto.getScanTimeOut().withNano(0)),
                            () -> attendance.addScan(dto.getScanTimeOut().withNano(0), ScanStatus.CHECK_OUT)
                    );
        }
        return attendanceRepository.save(attendance);
    }

    public void initializeAttendanceForToday() {
        LocalDate today = LocalDate.now();
        List<Organization> organizations = organizationRepository.findAll();

        for (Organization organization : organizations) {
            initializeAttendanceForOrganization(organization, today);
        }
    }

    private void initializeAttendanceForOrganization(Organization organization, LocalDate date) {

        List<Long> employeesIds = userRepository.findEmployeeIdsByOrganization(organization.getId());
        List<Long> employeesWithAttendance = attendanceRepository.findEmployeeIdsWithAttendanceForDateAndOrganization(date, organization.getId());
        List<Long> employeesNeedingAttendance = employeesIds.stream()
                .filter(id -> !employeesWithAttendance.contains(id))
                .collect(Collectors.toList());

        // Only proceed if there are employees who need attendance records
        if (!employeesNeedingAttendance.isEmpty()) {

            // Prepare SQL query for inserting attendance records
            String sql = "INSERT INTO attendances (user_id, date,seting_hours_id) VALUES (?, ?, ?) ON CONFLICT (user_id, date) DO NOTHING";
            Date sqlDate = Date.valueOf(date);

            // Prepare batch arguments
            List<Object[]> batchArgs = employeesNeedingAttendance.stream()
                    .map(id -> {
                        // Retrieve user information by user ID
                        UserDto user = userService.getUserInfo(id);

                        // Skip users with "active_status" equal to "N"
                        if ("N".equals(user.getActiveStatus())) {
                            return null; // Do not include users with inactive status in the batch
                        }

                        System.out.println("user info");
                        // Work hours are per company: never attach another company's hour set.
                        HourSet hours = user.getDefaultWorkHour();
                        if (hours == null || (hours.getOrgId() != null && !hours.getOrgId().equals(organization.getId()))) {
                            hours = companySettings.defaultHourSet(organization.getId());
                        }
                        return new Object[]{user.getId(),sqlDate,hours.getId()};
                    })
                    .filter(Objects::nonNull) // Remove any null entries (inactive users)
                    .collect(Collectors.toList());
            jdbcTemplate.batchUpdate(sql, batchArgs);
        }
    }

}
