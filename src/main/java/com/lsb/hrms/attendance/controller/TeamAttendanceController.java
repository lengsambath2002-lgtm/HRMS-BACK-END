package com.lsb.hrms.attendance.controller;

import com.lsb.hrms.attendance.service.AttendanceReportService;
import com.lsb.hrms.attendance.dto.AttendanceDailySummaryDto;
import com.lsb.hrms.attendance.dto.AttendanceLedgerDto;
import com.lsb.hrms.attendance.dto.AttendanceListResponseDto;
import com.lsb.hrms.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Attendance reports for managers and HR (by permission): one person's days, the ledger, and the detailed list. */
@RestController
@RequestMapping("/team/attendance")
@RequiredArgsConstructor
@Tag(name = "Team attendance")
public class TeamAttendanceController {
    private final com.lsb.hrms.employee.service.RoleService roleService;

    private final AttendanceReportService attendanceReportService;

    @GetMapping("/daily")
    @Operation(summary = "Get user attendances by organization", description = "Retrieves attendance summary for a specific user within the organization for a date range. Optional filter: comma-separated values from LT15, 15TO60, GT60, MISS_IN, MISS_OUT, MISS_BOTH")
    public ResponseEntity<ApiResponse<List<AttendanceDailySummaryDto>>> getUserAttendancesByOrganization(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam String loginId,
            @RequestParam(required = false) String filter
    ) {
        roleService.requirePermission("attendance.manage");
        List<AttendanceDailySummaryDto> response = attendanceReportService.listUserByTypeOfTotalAttendanceByOrganization(
                startDate,
                endDate,
                loginId,
                filter
        );
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Attendances by Organization successfully",
                response,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/ledger")
    @Operation(summary = "Get attendance ledger by organization", description = "Retrieves attendance ledger records filtered by organization, department, and users for a date range")
    public ResponseEntity<ApiResponse<List<AttendanceLedgerDto>>> getAttendanceLedgerByOrganization(
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD,
            @RequestParam(name = "loginId", required = false, defaultValue = "") List<String> loginId
    ) {
        roleService.requirePermission("attendance.manage");

        List<AttendanceLedgerDto> response = attendanceReportService.listAttendanceLedgerByOrganization(
                startDate, endDate,dvsn_CD,loginId);

        String message;
        if (!dvsn_CD.isBlank() && response.isEmpty()) {
            message = "No attendance data found for department code: " + dvsn_CD;
        } else if (response.isEmpty()) {
            message = "No attendance data found for the selected filters.";
        } else {
            message = "Get Attendances by Organization successfully";
        }

        return ResponseEntity.ok(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                message,
                response,
                LocalDateTime.now()
        ));
    }

}
