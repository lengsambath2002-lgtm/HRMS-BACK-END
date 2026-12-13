package com.kosign.bizweb_lms.attendance.controller;

import com.kosign.bizweb_lms.attendance.service.AttendanceReportService;

import com.kosign.bizweb_lms.attendance.dto.AttendanceDailySummaryDto;
import com.kosign.bizweb_lms.attendance.dto.AttendanceLedgerDto;
import com.kosign.bizweb_lms.attendance.dto.AttendanceListResponseDto;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.attendance.service.AttendanceService;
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


@RestController
@RequestMapping("/new/manager/admin/attendances")
@RequiredArgsConstructor
@Tag(name = "New/Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class NewManagerAdminAttendanceController {
    private final AttendanceService attendanceService;
    private final AttendanceReportService attendanceReportService;

//    @GetMapping("/allAttendances")
//    @Operation(summary = "Get all attendances by organization", description = "Retrieves paginated list of all attendances within the organization for a date range")
//    public ResponseEntity<ApiResponse<AttendanceListResponseDto>> getAttendancesByOrganization(
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
//            @RequestParam(defaultValue = "0") int page,
//            @RequestParam int size,
//            @RequestParam(defaultValue = "DESC"
//            ) String sortDirection) {
//        AttendanceListResponseDto response = attendanceService.listAttendanceByOrganization(startDate, endDate, page,size,sortDirection);
//        return new ResponseEntity<>(new ApiResponse<>(
//                true,
//                HttpStatus.OK.value(),
//                "Get Attendances by Organization successfully",
//                response,
//                LocalDateTime.now()
//        ), HttpStatus.OK);
//    }

    @GetMapping("/userAttendances")
    @Operation(summary = "Get user attendances by organization", description = "Retrieves attendance summary for a specific user within the organization for a date range. Optional filter: comma-separated values from LT15, 15TO60, GT60, MISS_IN, MISS_OUT, MISS_BOTH")
    public ResponseEntity<ApiResponse<List<AttendanceDailySummaryDto>>> getUserAttendancesByOrganization(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam String loginId,
            @RequestParam(required = false) String filter
    ) {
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

        List<AttendanceLedgerDto> response = attendanceReportService.listAttendanceLedgerByOrganization(
                startDate, endDate,dvsn_CD,loginId);

        // Custom message if dvsn_CD was provided but resulted in no data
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

    @GetMapping("/users_attendance_detail")
    @Operation(summary = "Get detailed user attendance summary", description = "Retrieves detailed attendance summary with original records filtered by users and department. Optional filter: comma-separated values from LT15, 15TO60, GT60, MISS_IN, MISS_OUT, MISS_BOTH")
    public ResponseEntity<ApiResponse<List<AttendanceDailySummaryDto>>> getAttendanceSummaryWithDetail(
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "loginId", required = false, defaultValue = "") List<String> loginId,
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD,
            @RequestParam(name = "filter", required = false) String filter
    ){
        List<AttendanceDailySummaryDto> response = attendanceReportService.listAttendanceOriginal(
                startDate, endDate,loginId,dvsn_CD,filter);

        // Custom message if dvsn_CD was provided but resulted in no data
        String message;
        if  (response.isEmpty()) {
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
