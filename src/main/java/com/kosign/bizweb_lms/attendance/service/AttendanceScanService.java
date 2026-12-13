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

/** The older scan check-in / check-out endpoints (QR scan key and location). */
@Service
@RequiredArgsConstructor
public class AttendanceScanService {

    private final AttendanceRepository attendanceRepository;
    private final UserService userService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final DeviceManagementRepository deviceManagementRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.checkin.service.CheckInService> checkInService;
    @Value("${SCAN_KEY}")
    private String SCAN_KEY;

    private void recordScanCheckIn(User user) {
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_IN;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);
        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();
            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }
    }

    private void recordScanCheckOut(User user) {
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_OUT;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);
        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();
            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }
    }

    // recordScanCheckIn with checking ip check can access inside local network
    public void recordScanCheckIn() {
        User user = userService.getLoggedInUser();
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_IN;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);
        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();

            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }

    }

    // recordScanCheckOut with checking ip check can access inside local network
    public void recordScanCheckOut() {
        User user = userService.getLoggedInUser();
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_OUT;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);

        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();

            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }
    }

    public void recordScanCheckIn(LocationRequest locationRequest, String scanKey) throws Exception {
        User user = userService.getLoggedInUser();

        // find Active device
        deviceManagementRepository.findAllByUserId(user.getId())
                .stream()
                .filter(device -> device.getStatus() == DeviceStatus.ACTIVE)
                .findAny()
                .orElseThrow(()-> new NotFoundExceptionClass("No Active device found. Please contact to Admin."));

        // Step 0: Validate scan key
        if (scanKey == null || !encoder.matches(scanKey,SCAN_KEY)) {
            throw new BadRequestException("Invalid scan key");
        }

        Organization org = user.getOrganization();
        // Step 1: Validate location input
        if (locationRequest == null ||
                locationRequest.getLatitude() == null ||
                locationRequest.getLongitude() == null) {
            throw new BadRequestException("Latitude or longitude cannot be null.");
        }

        double userLat = locationRequest.getLatitude();
        double userLng = locationRequest.getLongitude();
        GeoUtils.validateCoordinate(userLat, userLng);

        // Step 2: inside one of the company's check-in locations (same rule as the new check-in,
        // CheckInService.locationAt), not the old single office saved on the organization.
        if (org == null) throw new BadRequestException("Organization not set");
        // iPhones report a less precise position; keep the old 40 m extra for them
        double buffers = "ios".equalsIgnoreCase(locationRequest.getOs()) ? 40.0 : 0.0;
        checkInService.getObject().locationAt(org, userLat, userLng, buffers); // throws when outside (check-in)

        // Step 5: Record attendance
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_IN;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);
        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();

            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }

    }

    public void recordScanCheckOut(LocationRequest locationRequest, String scanKey) throws Exception {
        User user = userService.getLoggedInUser();

        // find Active device
        deviceManagementRepository.findAllByUserId(user.getId())
                .stream()
                .filter(device -> device.getStatus() == DeviceStatus.ACTIVE)
                .findAny()
                .orElseThrow(()-> new NotFoundExceptionClass("No Active device found. Please contact to Admin."));

        // Step 0: Validate scan key
        if (scanKey == null || !encoder.matches(scanKey,SCAN_KEY)) {
            throw new BadRequestException("Invalid scan key");
        }

        Organization org = user.getOrganization();

        // Step 1: Validate location input
        if (locationRequest == null ||
                locationRequest.getLatitude() == null ||
                locationRequest.getLongitude() == null) {
            throw new BadRequestException("Latitude or longitude cannot be null.");
        }

        double userLat = locationRequest.getLatitude();
        double userLng = locationRequest.getLongitude();

        // ✅ Coordinate range check
        GeoUtils.validateCoordinate(userLat, userLng);

        // Step 2: inside one of the company's check-in locations (same rule as the new check-in,
        // CheckInService.locationAt), not the old single office saved on the organization.
        if (org == null) throw new BadRequestException("Organization not set");
        // iPhones report a less precise position; keep the old 40 m extra for them
        double buffers = "ios".equalsIgnoreCase(locationRequest.getOs()) ? 40.0 : 0.0;
        checkInService.getObject().locationAt(org, userLat, userLng, buffers); // throws when outside (check-out)
        LocalDate attendanceDate = LocalDate.now();
        LocalTime currentTime = LocalTime.now().withNano(0);
        ScanStatus scanStatus = ScanStatus.CHECK_OUT;

        Optional<Attendance> todayAttendance = attendanceRepository.findByUserAndDate(user, attendanceDate);

        if (todayAttendance.isPresent()) {
            Attendance attendance = todayAttendance.get();

            attendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(attendance);
        } else {
            Attendance newAttendance = new Attendance();
            newAttendance.setUser(user);
            newAttendance.setDate(attendanceDate);
            newAttendance.addScan(currentTime, scanStatus);
            attendanceRepository.save(newAttendance);
        }

    }
}
