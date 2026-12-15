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
