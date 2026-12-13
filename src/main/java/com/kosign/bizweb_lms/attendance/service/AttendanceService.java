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
    private final AttendancePenaltyService attendancePenaltyService;
    private final UserService userService;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final JdbcTemplate jdbcTemplate;
    private final LeaveRepository leaveRepository;
    private final ManageUseRepository manageUseRepository;
    private final ManageUserSevice manageUserSevice;
    private final OverTimeRequestRepository overTimeRequestRepository;
    private final PublicHolidayRespository publicHolidayRespository;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final HourSetRepository hourSetRepository;
    private final WorkHourSetService workHourSetService;
    private final DeviceManagementRepository deviceManagementRepository;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.common.tenant.CompanySettings companySettings;
    // lazy: the old scan endpoints check the place with the new check-in's location rule
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.checkin.service.CheckInService> checkInService;

    @Value("${SCAN_KEY}")
    private String SCAN_KEY;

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


    public boolean isWeekend(LocalDate date) {
        return date.getDayOfWeek().getValue() >= 6;
    }

//    public boolean isHoliday(LocalDate date) {
//        int year = DateUtils.getCurrentYear();
//        List<HolidayDto> holidays = holidayService.getPublicHolidays();
//        String formattedDate = date.toString();
//        return holidays.stream().anyMatch(holiday -> holiday.getDate().equals(formattedDate));
//    }

    private boolean isHoliday(String orgId, LocalDate date) {
        List<Public_Holiday> holidays = publicHolidayRespository.findByOrgIdOrderByDateAsc(orgId);
        String formattedDate = date.toString();
        return holidays.stream().anyMatch(holiday -> holiday.getDate().equals(formattedDate));
    }


//    private boolean isHoliday(LocalDate date) {
//        List<Public_Holiday> holidays = publicHolidayRespository.findAll();
//        // Convert the LocalDate to a String format "yyyy-MM-dd"
//        String formattedDate = date.toString();
//        return holidays.stream().anyMatch(holiday -> holiday.getDate().equals(formattedDate));
//    }


//    public AttendanceListResponseDto listAttendanceByDepartment(
//            Long departmentId, LocalDate startDate, LocalDate endDate, int page, int size, String sortDirection) {
//
//        if (startDate.isAfter(endDate)) {
//            throw new InternalServerErrorException("Start date must be after endDate");
//        }
//        User user = userService.getLoggedInUser();
//        Department department = departmentRepository.findById(departmentId)
//                .orElseThrow(() -> new NotFoundExceptionClass("Department not found"));
//
//        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
//
//        // Create Pageable with sorting by 'date' field
//        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "date"));
//
//        Page<Attendance> attendancePage = attendanceRepository.findByDepartmentAndDateBetweenWithScans(
//                department, startDate, endDate, pageable);
//
//        LocalDate today = LocalDate.now();
//        LocalTime nowTime = LocalTime.now(); // current time
//
//        LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//        LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//        List<Overtime> overtimeRequestList = overTimeRequestRepository.findAllByDepartmentAndRequestDateBetween(department, startDate, endDate);
//
//
//        List<AttendanceSummary> attendanceDTOs = attendancePage.getContent().stream()
//                .filter(attendance -> {
//                    LocalDate attendanceDate = attendance.getDate();
//
//                    boolean isWeekendOrHoliday = isWeekend(attendanceDate) || isHoliday(attendanceDate);
//
//                    // Check if there's an overtime request for this date
//                    boolean hasOvertimeRequest = overtimeRequestList.stream()
//                            .anyMatch(request -> request.getUser().getId().equals(attendance.getUser().getId())
//                                    && request.getOvertimeDate().isEqual(attendanceDate));
//
//                    // Only keep attendances that are on a weekend/holiday with an overtime request
//                    return (!isWeekendOrHoliday) || (isWeekendOrHoliday && hasOvertimeRequest);
//                })
//                .map(attendance -> {
//                    List<AttendanceScan> scans = attendance.getScans();
//                    CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime)) ? CheckInStatus.IN_PROGRESS : CheckInStatus.MISS_CHECK_IN;
//                    CheckOutStatus checkOutStatus = (attendance.getDate().isEqual(today)) ? CheckOutStatus.IN_PROGRESS : CheckOutStatus.MISS_CHECK_OUT;
//
//                    LocalTime check_In_Time = LocalTime.MIN;
//                    LocalTime check_Out_Time = LocalTime.MIN;
//                    String late_check_in_duration = "00:00:00";
//                    String early_check_out_duration = "00:00:00";
//
//                    ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(attendance.getUser().getLoginId());
//
//                    if (scans != null && !scans.isEmpty()) {
//                        for (AttendanceScan scan : scans) {
//                            if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
////                                    check_In_Time = LocalTime.parse(scan.getScanTime().toString(), scanTimeFormatter);
//                                check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                            }
//                        }
//
//                        for (int i = scans.size() - 1; i >= 0; i--) {
//                            AttendanceScan scan = scans.get(i);
//                            if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
////                                    check_Out_Time = LocalTime.parse(scan.getScanTime().toString(), scanTimeFormatter);
//                                check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                break;
//                            }
//                        }
//
//                        if (check_In_Time != null && !check_In_Time.equals(LocalTime.MIN)) {
//                            if (check_In_Time.isAfter(endWorkTime)) {
//                                checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                            } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                                checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                                late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time));
//
//                            } else {
//                                checkInStatus = CheckInStatus.NORMAL;
//                            }
//                        }
//
//                        if (check_Out_Time != null && !attendance.getDate().isEqual(today)) {
//                            if (check_Out_Time.equals(LocalTime.MIN)) {
//                                checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                            } else if (check_Out_Time.isBefore(startWorkTime)) {
//                                checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                            } else if (check_Out_Time.isBefore(endWorkTime)) {
//                                checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                                early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime));
//                            } else {
//                                checkOutStatus = CheckOutStatus.NORMAL;
//                            }
//                        }
//                    }
//                    attendanceRepository.save(attendance);
//                    return new AttendanceSummary(
//                            attendance.getId(),
//                            attendance.getDate(),
//                            attendance.getUser(),
//                            managerUserDto,
//                            scans,
//                            check_In_Time,
//                            checkInStatus,
//                            check_Out_Time,
//                            checkOutStatus,
//                            late_check_in_duration,
//                            early_check_out_duration
//                    );
//                })
//                .collect(Collectors.toList());
//
//        long presentCount = attendanceRepository.countPresentByDepartmentAndDateRange(department, startDate, endDate);
//        long absentCount = attendanceRepository.countAbsentByDepartmentAndDateRange(department, startDate, endDate);
//
//        AttendanceListResponseDto response = new AttendanceListResponseDto();
//        response.setAttendances(attendanceDTOs);
//        response.setTotalPages(attendancePage.getTotalPages());
//        response.setTotalElements(attendancePage.getTotalElements());
//        response.setCurrentPage(attendancePage.getNumber());
//        response.setCount_present(presentCount);
//        response.setCount_absent(absentCount);
//
//        return response;
//    }


//    public AttendanceListResponseDto listAttendanceByOrganization(LocalDate startDate, LocalDate endDate, int page, int size, String sortDirection) {
//        User user = userService.getLoggedInUser();
//        if (startDate.isAfter(endDate)) {
//            throw new InternalServerErrorException("Start date must be after endDate");
//        }
//        List<Long> managerIds = manageUseRepository.findManagerIdsByUserId(user.getId());
//        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
//        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "date"));
//        if (user.getRoles().contains(Role.HR_ADMIN)) {
//            Organization organization = user.getOrganization();
//            Page<Attendance> attendancePage = attendanceRepository.findByUserOrganizationAndDateBetweenWithScansAndDepartment(organization, startDate, endDate, pageable);
//
//            LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//            LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//
//            List<Overtime> overtimeRequests = overTimeRequestRepository.findAllByOrganizationAndOvertimeDateBetween(organization, startDate, endDate);
//
//            LocalDate today = LocalDate.now();
//            LocalTime nowTime = LocalTime.now(); // current time
//
//            List<AttendanceSummary> attendanceDTOs = attendancePage.getContent().stream()
//                    .filter(attendance -> {
//                        LocalDate attendanceDate = attendance.getDate();
//
//                        boolean isWeekendOrHoliday = isWeekend(attendanceDate) || isHoliday(attendanceDate);
//
//                        // Check if there's an overtime request for this date
//                        boolean hasOvertimeRequest = overtimeRequests.stream()
//                                .anyMatch(request -> request.getUser().getId().equals(attendance.getUser().getId())
//                                        && request.getOvertimeDate().isEqual(attendanceDate));
//
//                        // Only keep attendances that are on a weekend/holiday with an overtime request
//                        return (!isWeekendOrHoliday) || (isWeekendOrHoliday && hasOvertimeRequest);
//                    })
//                    .map(attendance -> {
//                        List<AttendanceScan> scans = attendance.getScans();
//                        CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime)) ? CheckInStatus.IN_PROGRESS : CheckInStatus.MISS_CHECK_IN;
//                        CheckOutStatus checkOutStatus = (attendance.getDate().isEqual(today)) ? CheckOutStatus.IN_PROGRESS : CheckOutStatus.MISS_CHECK_OUT;
//
//
//                        LocalTime check_In_Time = LocalTime.MIN;
//                        LocalTime check_Out_Time = LocalTime.MIN;
//                        String late_check_in_duration = "00:00:00";
//                        String early_check_out_duration = "00:00:00";
//
//                        ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(attendance.getUser().getLoginId());
//
//                        if (scans != null && !scans.isEmpty()) {
//                            for (AttendanceScan scan : scans) {
//                                if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
//                                    check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                }
//                            }
//
//                            // Fetch the last CHECK_OUT
//                            for (int i = scans.size() - 1; i >= 0; i--) {
//                                AttendanceScan scan = scans.get(i);
//                                if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
//                                    check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                    break;
//                                }
//                            }
//
//                            if (check_In_Time != null && !check_In_Time.equals(LocalTime.MIN)) {
//                                if (check_In_Time.isAfter(endWorkTime)) {
//                                    checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                                } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                                    checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                                    late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time));
//
//                                } else {
//                                    checkInStatus = CheckInStatus.NORMAL;
//                                }
//                            }
//
//                            if (check_Out_Time != null && !attendance.getDate().isEqual(today)) {
//                                if (check_Out_Time.equals(LocalTime.MIN)) {
//                                    checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                                } else if (check_Out_Time.isBefore(startWorkTime)) {
//                                    checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                                } else if (check_Out_Time.isBefore(endWorkTime)) {
//                                    checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                                    early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime));
//
//                                } else {
//                                    checkOutStatus = CheckOutStatus.NORMAL;
//                                }
//                            }
//                        }
//
//                        attendanceRepository.save(attendance);
//                        return new AttendanceSummary(attendance.getId(), attendance.getDate(), attendance.getUser(), managerUserDto, scans, check_In_Time, checkInStatus, check_Out_Time, checkOutStatus, late_check_in_duration, early_check_out_duration);
//                    })
//                    .collect(Collectors.toList());
//            long presentCount = attendanceRepository.countPresentByOrganizationAndDateRange(organization, startDate, endDate);
//            long absentCount = attendanceRepository.countAbsentByOrganizationAndDateRange(organization, startDate, endDate);
//            AttendanceListResponseDto response = new AttendanceListResponseDto();
//            response.setAttendances(attendanceDTOs);
//            response.setTotalPages(attendancePage.getTotalPages());
//            response.setTotalElements(attendancePage.getTotalElements());
//            response.setCurrentPage(attendancePage.getNumber());
//            response.setCount_present(presentCount);
//            response.setCount_absent(absentCount);
//            return response;
//        } else if (user.getRoles().contains(Role.MANAGER_ADMIN)) {
//            if (!user.getRoles().contains(Role.MANAGER_ADMIN)) {
//                throw new ForbiddenException("You do not have permission to view this resource");
//            }
//            Page<Attendance> attendancePage = attendanceRepository.findAttendanceByManagerId(user.getId(), startDate, endDate, pageable);
////            Page<Attendance> attendancePage = attendanceRepository.findByDepartmentNamesAndDateBetweenWithScans(departmentNames,startDate,endDate,pageable);
//
//            LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//            LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//            List<Overtime> overtimeRequests = overTimeRequestRepository
//                    .findAllOvertimeRequestByManagerId(user.getId(), startDate, endDate);
//            LocalDate today = LocalDate.now();
//            LocalTime nowTime = LocalTime.now(); // current time
//            List<AttendanceSummary> attendanceDTOs = attendancePage.getContent().stream()
//                    .filter(attendance -> {
//                        LocalDate attendanceDate = attendance.getDate();
//
//                        boolean isWeekendOrHoliday = isWeekend(attendanceDate) || isHoliday(attendanceDate);
//
//                        // Check if there's an overtime request for this date
//                        boolean hasOvertimeRequest = overtimeRequests.stream()
//                                .anyMatch(request -> request.getUser().getId().equals(attendance.getUser().getId())
//                                        && request.getOvertimeDate().isEqual(attendanceDate));
//
//
//                        return (!isWeekendOrHoliday) || (isWeekendOrHoliday && hasOvertimeRequest);
//                    })
//                    .map(attendance -> {
//                        List<AttendanceScan> scans = attendance.getScans();
//                        CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime)) ? CheckInStatus.IN_PROGRESS : CheckInStatus.MISS_CHECK_IN;
//
//                        CheckOutStatus checkOutStatus = (attendance.getDate().isEqual(today)) ? CheckOutStatus.IN_PROGRESS : CheckOutStatus.MISS_CHECK_OUT;
//
//                        LocalTime check_In_Time = LocalTime.MIN;
//                        LocalTime check_Out_Time = LocalTime.MIN;
//                        String late_check_in_duration = "00:00:00";
//                        String early_check_out_duration = "00:00:00";
//
//                        ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(attendance.getUser().getLoginId());
//
//                        if (scans != null && !scans.isEmpty()) {
//                            for (AttendanceScan scan : scans) {
//                                if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
//                                    check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                }
//                            }
//
//                            for (int i = scans.size() - 1; i >= 0; i--) {
//                                AttendanceScan scan = scans.get(i);
//                                if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
//                                    check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                    break;
//                                }
//                            }
//
//                            if (check_In_Time != null && !check_In_Time.equals(LocalTime.MIN)) {
//                                if (check_In_Time.isAfter(endWorkTime)) {
//                                    checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                                } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                                    checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                                    late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time));
//
//                                } else {
//                                    checkInStatus = CheckInStatus.NORMAL;
//                                }
//                            }
//
//                            if (check_Out_Time != null && !attendance.getDate().isEqual(today)) {
//                                if (check_Out_Time.equals(LocalTime.MIN)) {
//                                    checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                                } else if (check_Out_Time.isBefore(startWorkTime)) {
//                                    checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                                } else if (check_Out_Time.isBefore(endWorkTime)) {
//                                    checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                                    early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime));
//
//                                } else {
//                                    checkOutStatus = CheckOutStatus.NORMAL;
//                                }
//                            }
//                        }
//
//                        attendanceRepository.save(attendance);
//                        return new AttendanceSummary(attendance.getId(), attendance.getDate(), attendance.getUser(), managerUserDto, scans, check_In_Time, checkInStatus, check_Out_Time, checkOutStatus, late_check_in_duration, early_check_out_duration);
//                    })
//                    .collect(Collectors.toList());
//
////            long presentCount = attendanceRepository.countAllPresentByDepartmentAndDateRange(departmentNames,startDate,endDate);
////            long absentCount = attendanceRepository.countAllAbsentByDepartmentAndDateRange(departmentNames,startDate,endDate);
//
//            long presentCount = attendanceRepository.countAllPresentByManagerIdsAndDateRange(managerIds, startDate, endDate);
//            long absentCount = attendanceRepository.countAllAbsentByManagerIdsAndDateRange(managerIds, startDate, endDate);
//
//            AttendanceListResponseDto response = new AttendanceListResponseDto();
//            response.setAttendances(attendanceDTOs);
//            response.setTotalPages(attendancePage.getTotalPages());
//            response.setTotalElements(attendancePage.getTotalElements());
//            response.setCurrentPage(attendancePage.getNumber());
//            response.setCount_present(presentCount);
//            response.setCount_absent(absentCount);
//            return response;
//
//
//        } else {
//            throw new ForbiddenException("You do not have permission to view this resource");
//
//        }
//
//    }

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

    /*
*  recordScanCheckIn with checking ip check can access inside local network
* */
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

    /*
    * recordScanCheckOut with checking ip check can access inside local network
    * */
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

    // track with user lacation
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


//    public List<AttendanceSummary> getFirstAndLastScansByUser(LocalDate startDate, LocalDate endDate, int page, int size, String sortDirection) {
//        User user = userService.getLoggedInUser();
//        if (startDate.isAfter(endDate)) {
//            throw new InternalServerErrorException("Start date must be after endDate");
//        }
//        Sort.Direction direction = Sort.Direction.fromString(sortDirection.toUpperCase());
//        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, "date"));
//
//        Page<Attendance> attendancePage = attendanceRepository.findByUserAndDateBetween(user, startDate, endDate, pageable);
//
//        LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//        LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//        List<Overtime> overtimeRequests = overTimeRequestRepository.findAllByUserAndRequestDateBetween(user, startDate, endDate); // Retrieve overtime entries
//
//        LocalDate today = LocalDate.now();
//        LocalTime nowTime = LocalTime.now(); // current time
//
//        return attendancePage.getContent().stream()
//                .filter(attendance -> {
//                    LocalDate attendanceDate = attendance.getDate();
//                    boolean isWeekend = isWeekend(attendanceDate);
//                    boolean isHoliday = isHoliday(attendanceDate);
//                    boolean hasMatchingOvertime = overtimeRequests.stream()
//                            .anyMatch(overtime -> overtime.getOvertimeDate().isEqual(attendanceDate));
//
//                    return (!isWeekend && !isHoliday) || ((isWeekend || isHoliday) && hasMatchingOvertime);
//                })
//                .map(attendance -> {
//                    System.out.println("attendance: " + attendance.toString());
//                    List<AttendanceScan> scans = attendance.getScans();
//                    CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime)) ? CheckInStatus.IN_PROGRESS : CheckInStatus.MISS_CHECK_IN;
//                    CheckOutStatus checkOutStatus = (attendance.getDate().isEqual(today)) ? CheckOutStatus.IN_PROGRESS : CheckOutStatus.MISS_CHECK_OUT;
//                    LocalTime check_In_Time = LocalTime.MIN;
//                    LocalTime check_Out_Time = LocalTime.MIN;
//                    String late_check_in_duration = "00:00:00";
//                    String early_check_out_duration = "00:00:00";
//
//                    if (scans != null && !scans.isEmpty()) {
//
//                        for (AttendanceScan scan : scans) {
//                            if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
//                                check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//
//                            }
//                        }
//
//                        for (int i = scans.size() - 1; i >= 0; i--) {
//                            AttendanceScan scan = scans.get(i);
//                            if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
//                                check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                break;
//                            }
//                        }
//                        if (check_In_Time != null && !check_In_Time.equals(LocalTime.MIN)) {
//                            if (check_In_Time.isAfter(endWorkTime)) {
//                                checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                            } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                                checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                                late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time)); // Calculate late check-in duration
//                            } else {
//                                checkInStatus = CheckInStatus.NORMAL;
//                            }
//                        }
//
//                        if (check_Out_Time != null && !check_Out_Time.equals(LocalTime.MIN)) {
//                            LocalTime onePm = LocalTime.of(13, 0); // 1:00 PM
//                            if (check_Out_Time.isBefore(onePm)) {
//                                checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                            } else if (check_Out_Time.isBefore(endWorkTime)) {
//                                checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                                early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime)); // Calculate early check-out duration
//                            } else {
//                                checkOutStatus = CheckOutStatus.NORMAL;
//                            }
//                        }
//                    }
//                    ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(attendance.getUser().getLoginId());
//                    attendanceRepository.save(attendance);
//
//                    return new AttendanceSummary(
//                            attendance.getId(),
//                            attendance.getDate(),
//                            attendance.getUser(),
//                            managerUserDto,
//                            scans,
//                            check_In_Time,
//                            checkInStatus,
//                            check_Out_Time,
//                            checkOutStatus,
//                            late_check_in_duration,
//                            early_check_out_duration
//                    );
//                })
//                .collect(Collectors.toList());
//    }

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

//    public List<NewAttendanceSummary> getFirstAndLastScansByUsers(LocalDate startDate, LocalDate endDate, int page, int size, String sortDirection) {
//
//        User user = userService.getLoggedInUser();
//
//        if (startDate.isAfter(endDate)) {
//            throw new InternalServerErrorException("Start date must be before or equal to endDate");
//        }
//
//        List<LocalDate> allDates = new ArrayList<>(startDate.datesUntil(endDate.plusDays(1)).toList());
//
//        if ("ASC".equalsIgnoreCase(sortDirection)) {
//            // do nothing, ascending order by default
//        } else if ("DESC".equalsIgnoreCase(sortDirection)) {
//            Collections.reverse(allDates);
//        } else {
//            throw new IllegalArgumentException("Invalid sortDirection: " + sortDirection);
//        }
//
//        // Fetch all attendances for user and date range
//        List<Attendance> attendances = attendanceRepository.findByUserAndDateBetween(user, startDate, endDate);
//
//        // Map attendance by date for quick lookup
//        Map<LocalDate, Attendance> attendanceMap = attendances.stream()
//                .collect(Collectors.toMap(Attendance::getDate, a -> a));
//
//        // Pagination on dates
//        int fromIndex = page * size;
//        if (fromIndex >= allDates.size()) {
//            return Collections.emptyList();
//        }
//        int toIndex = Math.min(fromIndex + size, allDates.size());
//        List<LocalDate> pageDates = allDates.subList(fromIndex, toIndex);
//
//        // Work time range
//        LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//        LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//
//        LocalDate today = LocalDate.now();
//        LocalTime nowTime = LocalTime.now();
//
//        // Fetch manager info once
//        ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(user.getLoginId());
//
//        return pageDates.stream()
//                .map(date -> {
//                    Attendance attendance = attendanceMap.get(date);
//                    List<AttendanceScan> scans = (attendance != null && attendance.getScans() != null)
//                            ? attendance.getScans()
//                            : Collections.emptyList();
//
//                    // Default statuses
//                    CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime))
//                            ? CheckInStatus.IN_PROGRESS
//                            : CheckInStatus.MISS_CHECK_IN;
//
//                    CheckOutStatus checkOutStatus = (attendance != null && date.isEqual(today))
//                            ? CheckOutStatus.IN_PROGRESS
//                            : CheckOutStatus.MISS_CHECK_OUT;
//
//                    LocalTime check_In_Time = LocalTime.MIN;
//                    LocalTime check_Out_Time = LocalTime.MIN;
//                    String late_check_in_duration = "00:00:00";
//                    String early_check_out_duration = "00:00:00";
//
//                    // Weekend check
//                    DayOfWeek dayOfWeek = date.getDayOfWeek();
//                    String weekendDay = (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY)
//                            ? dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) : null;
//
//                    // Holiday check
//                    String holidayName = holidayRepository.findAll().stream()
//                            .filter(holiday -> date.toString().equals(holiday.getDate()))
//                            .map(Holiday::getName)
//                            .findFirst()
//                            .orElse(null);
//
//                    if (!scans.isEmpty()) {
//                        // First check-in
//                        for (AttendanceScan scan : scans) {
//                            if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
//                                check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                            }
//                        }
//
//                        // Last check-out
//                        for (int i = scans.size() - 1; i >= 0; i--) {
//                            AttendanceScan scan = scans.get(i);
//                            if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
//                                check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                                break;
//                            }
//                        }
//
//                        // Check-in evaluation
//                        if (!check_In_Time.equals(LocalTime.MIN)) {
//                            if (check_In_Time.isAfter(endWorkTime)) {
//                                checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                            } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                                checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                                late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time));
//                            } else {
//                                checkInStatus = CheckInStatus.NORMAL;
//                            }
//                        }
//
//                        // Check-out evaluation
//                        if (!check_Out_Time.equals(LocalTime.MIN)) {
//                            LocalTime onePm = LocalTime.of(13, 0); // 1:00 PM
//                            if (check_Out_Time.isBefore(onePm)) {
//                                checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                            } else if (check_Out_Time.isBefore(endWorkTime)) {
//                                checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                                early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime));
//                            } else {
//                                checkOutStatus = CheckOutStatus.NORMAL;
//                            }
//                        }
//                    }
//
//                    return new NewAttendanceSummary(
//                            (attendance != null) ? attendance.getId() : 0L,
//                            date,
//                            user,
//                            managerUserDto,
//                            scans,
//                            check_In_Time,
//                            checkInStatus,
//                            check_Out_Time,
//                            checkOutStatus,
//                            late_check_in_duration,
//                            early_check_out_duration,
//                            holidayName,
//                            weekendDay
//                    );
//                })
//                .collect(Collectors.toList());
//    }

//    public AttendanceSummary getAttendanceById(Long id) {
//        User user = userService.getLoggedInUser();
//        Optional<Attendance> optionalAttendance = attendanceRepository.findById(id);
//
//        if (optionalAttendance.isPresent()) {
//            LocalTime startWorkTime = parseAndFormatTime(user.getDefault_work_hour().getStartWorkTime());
//            LocalTime endWorkTime = parseAndFormatTime(user.getDefault_work_hour().getEndWorkTime());
//            Attendance attendance = optionalAttendance.get();
//            LocalDate today = LocalDate.now();
//            LocalTime nowTime = LocalTime.now(); // current time
//
//
//            List<AttendanceScan> scans = attendance.getScans();
//            CheckInStatus checkInStatus = (nowTime.isBefore(startWorkTime)) ? CheckInStatus.IN_PROGRESS : CheckInStatus.MISS_CHECK_IN;
//            LocalDate attendanceDate = attendance.getDate();
//
//            CheckOutStatus checkOutStatus = attendanceDate.isEqual(today) ? CheckOutStatus.IN_PROGRESS : CheckOutStatus.MISS_CHECK_OUT;
//            LocalTime check_In_Time = LocalTime.MIN;
//            LocalTime check_Out_Time = LocalTime.MIN;
//            String late_check_in_duration = "00:00:00";
//            String early_check_out_duration = "00:00:00";
//
//            if (scans != null && !scans.isEmpty()) {
//                for (AttendanceScan scan : scans) {
//                    if (scan.getScanStatus() == ScanStatus.CHECK_IN && check_In_Time.equals(LocalTime.MIN)) {
//                        check_In_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                    }
//                }
//
//                for (int i = scans.size() - 1; i >= 0; i--) {
//                    AttendanceScan scan = scans.get(i);
//                    if (scan.getScanStatus() == ScanStatus.CHECK_OUT) {
//                        check_Out_Time = scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
//                        break;
//                    }
//                }
//
//                if (check_In_Time != null && !check_In_Time.equals(LocalTime.MIN)) {
//                    if (check_In_Time.isAfter(endWorkTime)) {
//                        checkInStatus = CheckInStatus.MISS_CHECK_IN;
//                    } else if (check_In_Time.isAfter(startWorkTime.plusMinutes(1))) {
//                        checkInStatus = CheckInStatus.LATE_CHECK_IN;
//                        late_check_in_duration = formatDuration(Duration.between(startWorkTime, check_In_Time));
//
//                    } else {
//                        checkInStatus = CheckInStatus.NORMAL;
//                    }
//                }
//
//                if (check_Out_Time != null && !attendance.getDate().isEqual(today)) {
//                    if (check_Out_Time.equals(LocalTime.MIN)) {
//                        checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                    } else if (check_Out_Time.isBefore(startWorkTime)) {
//                        checkOutStatus = CheckOutStatus.MISS_CHECK_OUT;
//                    } else if (check_Out_Time.isBefore(endWorkTime)) {
//                        checkOutStatus = CheckOutStatus.EARLY_CHECK_OUT;
//                        early_check_out_duration = formatDuration(Duration.between(check_Out_Time, endWorkTime));
//                    } else {
//                        checkOutStatus = CheckOutStatus.NORMAL;
//                    }
//                }
//            }
//
//            ManagerUserDto managerUserDto = manageUserSevice.getUserWithManagersDto(attendance.getUser().getLoginId());
//            attendanceRepository.save(attendance);
//
//            return new AttendanceSummary(
//                    attendance.getId(),
//                    attendance.getDate(),
//                    attendance.getUser(),
//                    managerUserDto,
//                    scans,
//                    check_In_Time,
//                    checkInStatus,
//                    check_Out_Time,
//                    checkOutStatus,
//                    late_check_in_duration,
//                    early_check_out_duration
//            );
//        } else {
//            throw new NotFoundExceptionClass("Attendance ID not found");
//        }
//    }

    private String formatDuration(Duration duration) {
        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();
        return String.format("%d:%02d:%02d", hours, minutes, seconds);
    }

    private LocalTime parseAndFormatTime(String time) {
        time = time.replaceAll("\\s+", " ").trim();

        if (time.matches("\\d{2}:\\d{2} (AM|PM)")) {
            time = time.replaceAll(" (AM|PM)", "");
        }

        try {
            if (time.toUpperCase().contains("AM") || time.toUpperCase().contains("PM")) {
                DateTimeFormatter amPmFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
                return LocalTime.parse(time.toUpperCase(), amPmFormatter);
            } else {
                DateTimeFormatter workHourFormatter = DateTimeFormatter.ofPattern("H:mm");
                return LocalTime.parse(time, workHourFormatter);
            }
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid time format: " + time, e);
        }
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

    private LocalTime getFirstCheckInTime(List<AttendanceScan> scans) {
        for (AttendanceScan scan : scans) {
            if (scan.getScanStatus() == ScanStatus.CHECK_IN) {
                return scan.getScanTime().truncatedTo(ChronoUnit.SECONDS);
            }
        }
        return null;
    }

    public List<AttendancePenaltyProjection> getAttendancePenalty(
            LocalDate startDate, LocalDate endDate) {
        User me = userService.getLoggedInUser();
        // follows the company's attendance rules (off / warn / deduct, rates, grace period)
        return attendancePenaltyService.forEmployee(
                com.kosign.bizweb_lms.common.tenant.CompanySettings.orgOf(me), me.getLoginId(), startDate, endDate);
    }

}
