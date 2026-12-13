package com.kosign.bizweb_lms.attendance.controller;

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

@RestController
@RequestMapping("/manager/admin/attendances")
@RequiredArgsConstructor
@Tag(name = "Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class ManagerAdminAttendanceController {
    private final AttendanceService attendanceService;

//    @GetMapping("/allAttendances")
//    @Operation(summary = "Get all attendances by organization", description = "Retrieves paginated list of all attendances within the organization for a date range")
//    public ResponseEntity<ApiResponse<AttendanceListResponseDto>> getAttendancesByOrganization(
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
//            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
//            @RequestParam(defaultValue = "0") int page,
//            @RequestParam int size,
//            @RequestParam(defaultValue = "DESC") String sortDirection) {
//
//        try {
//            AttendanceListResponseDto response = attendanceService.listAttendanceByOrganization(startDate, endDate, page,size,sortDirection);
//            return new ResponseEntity<>(new ApiResponse<>(
//                    true,
//                    HttpStatus.OK.value(),
//                    "Get Attendances by Organization successfully",
//                    response,
//                    LocalDateTime.now()
//            ), HttpStatus.OK);
//        } catch (Exception e) {
//            return new ResponseEntity<>(new ApiResponse<>(
//                    false,
//                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
//                    "Fail to Get Attendances by Organization: " + e.getMessage(),
//                    null,
//                    LocalDateTime.now()
//            ), HttpStatus.FORBIDDEN);
//        }
//    }
}
