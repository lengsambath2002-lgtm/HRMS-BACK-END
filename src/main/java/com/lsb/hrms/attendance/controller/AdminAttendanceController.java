package com.lsb.hrms.attendance.controller;

import com.lsb.hrms.attendance.service.AttendanceReportService;

import com.lsb.hrms.attendance.dto.AttendanceListResponseDto;
import com.lsb.hrms.attendance.dto.AttendanceSettingHourDto;

import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.attendance.service.AttendanceService;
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
