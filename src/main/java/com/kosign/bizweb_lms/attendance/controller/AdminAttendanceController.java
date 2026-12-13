package com.kosign.bizweb_lms.attendance.controller;

import com.kosign.bizweb_lms.attendance.service.AttendanceReportService;

import com.kosign.bizweb_lms.attendance.dto.AttendanceListResponseDto;
import com.kosign.bizweb_lms.attendance.dto.AttendanceSettingHourDto;
import com.kosign.bizweb_lms.attendance.dto.CurrentAttendanceDto;

import com.kosign.bizweb_lms.attendance.model.Attendance;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.attendance.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/attendances")
@RequiredArgsConstructor
public class AdminAttendanceController {

    private final AttendanceService attendanceService;

    private final AttendanceReportService attendanceReportService;

    @GetMapping("/all-attendance/total/current-date")
    @Operation(summary = "Get current date attendance summary", description = "Retrieves attendance summary for all users on the current date")
    public ResponseEntity<ApiResponse<CurrentAttendanceDto>> getAllTotalAttendanceCurrentDate() {
        CurrentAttendanceDto currentAttendanceDto = attendanceReportService.getAttendanceSummaryForToday();
        try {
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get All Attendance successfully",
                    currentAttendanceDto,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get current attendance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }

    }

//    @GetMapping("/department/{department_id}")
//    @Operation(summary = "Get attendance by department", description = "Retrieves paginated list of attendance records for a specific department within a date range")
//    public ResponseEntity<ApiResponse<AttendanceListResponseDto>> getAttendanceByDepartment(
//            @PathVariable("department_id") long departmentId,
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
//            @RequestParam(defaultValue = "0") int page,
//            @RequestParam int size,
//            @RequestParam(defaultValue = "DESC") String sortDirection) {
//
//        try {
//            AttendanceListResponseDto attendanceListResponseDto = attendanceService.listAttendanceByDepartment(departmentId, startDate, endDate, page, size, sortDirection);
//            return new ResponseEntity<>(new ApiResponse<>(
//                    true,
//                    HttpStatus.OK.value(),
//                    "Get Attendance by department id  successfully",
//                    attendanceListResponseDto,
//                    LocalDateTime.now()
//            ), HttpStatus.OK);
//        } catch (Exception e) {
//            return new ResponseEntity<>(new ApiResponse<>(
//                    false,
//                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
//                    "Failed to get et Attendance by department id: " + e.getMessage(),
//                    null,
//                    LocalDateTime.now()
//            ), HttpStatus.INTERNAL_SERVER_ERROR);
//        }
//    }

    @PutMapping("/{attendance_id}")
    @Operation(summary = "Update attendance", description = "Updates attendance record settings including work hours for a specific attendance ID")
    public ResponseEntity<ApiResponse<Attendance>> updateAttendance(
            @PathVariable("attendance_id") long attendanceId,
            @RequestBody AttendanceSettingHourDto attendanceSettingHourDto
    ) throws Exception {

        Attendance attendance = attendanceService.updateAttendanceById(attendanceId, attendanceSettingHourDto);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "update Attendance successfully",
                attendance,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }


}
