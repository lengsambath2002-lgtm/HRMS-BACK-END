package com.lsb.hrms.attendance.controller;

import com.lsb.hrms.attendance.service.AttendanceReportService;

import com.lsb.hrms.attendance.dto.UserAttendancePresentResponseDto;
import com.lsb.hrms.attendance.model.AttendanceSummary;
import com.lsb.hrms.attendance.model.NewAttendanceSummary;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.attendance.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("/attendance")
@RequiredArgsConstructor
public class AttendanceController {
    private final AttendanceService attendanceService;
    private final AttendanceReportService attendanceReportService;
    private final HttpServletRequest request;

    @GetMapping("/me/present")
    @Operation(summary = "Get attendance by logged-in user", description = "Retrieves attendance records for the logged-in user within a date range with late and missed check-in counts. Optional filter: comma-separated values from LT15, 15TO60, GT60, MISS_IN, MISS_OUT, MISS_BOTH")
    public ResponseEntity<ApiResponse<UserAttendancePresentResponseDto>> getAllAttendenceByUserLogIn(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String filter) {
        UserAttendancePresentResponseDto result = attendanceReportService.getAttendanceByUserPresent(startDate, endDate, filter);
        if (result.getAttendance().isEmpty()) {
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "No attendance records found for the given date range",
                    result,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        }
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get All Attendance successfully",
                result,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

}
