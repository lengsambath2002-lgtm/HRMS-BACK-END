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

@Service
@RequiredArgsConstructor
public class AttendanceService {
    private final AttendanceRepository attendanceRepository;
    private final UserService userService;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final HourSetRepository hourSetRepository;
    private final com.lsb.hrms.common.tenant.CurrentCompany currentCompany;
    private final com.lsb.hrms.common.tenant.CompanySettings companySettings;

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
