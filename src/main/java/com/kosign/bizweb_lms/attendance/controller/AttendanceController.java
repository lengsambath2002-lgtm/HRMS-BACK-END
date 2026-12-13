package com.kosign.bizweb_lms.attendance.controller;

import com.kosign.bizweb_lms.attendance.service.AttendanceScanService;
import com.kosign.bizweb_lms.attendance.service.AttendanceReportService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kosign.bizweb_lms.auth.dto.OtpConfirmRequest;
import com.kosign.bizweb_lms.attendance.dto.UserAttendancePresentResponseDto;
import com.kosign.bizweb_lms.attendance.model.AttendanceSummary;
import com.kosign.bizweb_lms.attendance.model.NewAttendanceSummary;
import com.kosign.bizweb_lms.checkin.model.LocationRequest;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.attendance.service.AttendanceService;
import com.kosign.bizweb_lms.auth.service.OtpService;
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
    private final AttendanceScanService attendanceScanService;
    private final AttendanceReportService attendanceReportService;
    private final HttpServletRequest request;
    private final OtpService otpService;

    @PostMapping("/check_in_scan_ip")
    @Operation(summary = "Record scan check-in with IP", description = "Records check-in attendance using IP address verification with OTP confirmation")
    public ResponseEntity<?> recordScanCheckIn(@RequestBody OtpConfirmRequest request) {
        try {
            //step 1: confirm otp with detailed response
            ResponseEntity<?> otpResponse = otpService.verifyWithDetails(request.getUserId(), request.getUseInttId(), request.getOtpCode());

            if (!otpResponse.getStatusCode().is2xxSuccessful()) {
                // Extract real error message from external API response
                String errorMessage = "Invalid OTP";
                String errorDetails = "Unknown error from external API";
                
                if (otpResponse.getBody() != null) {
                    try {
                        // Parse the JSON response to extract the actual error message
                        ObjectMapper objectMapper = new ObjectMapper();
                        JsonNode jsonNode = objectMapper.readTree(otpResponse.getBody().toString());
                        
                        // Extract the message field from the JSON response
                        if (jsonNode.has("message")) {
                            errorMessage = jsonNode.get("message").asText();
                        }
                        
                        // Use the full response body as details
                        errorDetails = otpResponse.getBody().toString();
                        
                    } catch (Exception e) {
                        // If JSON parsing fails, use the raw response body
                        errorDetails = otpResponse.getBody().toString();
                    }
                }
                
                return ResponseEntity.status(otpResponse.getStatusCode()).body(new ApiResponse<>(
                        false,
                        otpResponse.getStatusCode().value(),
                        errorMessage,
                        null,
                        LocalDateTime.now()
                ));
            }

            // Step 2: If OTP is valid, record check-in
            attendanceScanService.recordScanCheckIn();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Scan Check-In recorded successfully",
                    null,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            // Handle JSON parsing errors for OTP response
            if (e instanceof RuntimeException) {
                throw e; // Let GlobalException handle it
            }
            throw new RuntimeException("Failed to process check-in: " + e.getMessage(), e);
        }
    }

    @PostMapping("/check_out_scan_ip")
    @Operation(summary = "Record scan check-out with IP", description = "Records check-out attendance using IP address verification with OTP confirmation")
    public ResponseEntity<?> recordScanCheckOut(@RequestBody OtpConfirmRequest request) {
        try {
            //step 1: confirm otp with detailed response
            ResponseEntity<?> otpResponse = otpService.verifyWithDetails(request.getUserId(), request.getUseInttId(), request.getOtpCode());

            if (!otpResponse.getStatusCode().is2xxSuccessful()) {
                // Extract real error message from external API response
                String errorMessage = "Invalid OTP";
                String errorDetails = "Unknown error from external API";
                
                if (otpResponse.getBody() != null) {
                    try {
                        // Parse the JSON response to extract the actual error message
                        ObjectMapper objectMapper = new ObjectMapper();
                        JsonNode jsonNode = objectMapper.readTree(otpResponse.getBody().toString());
                        
                        // Extract the message field from the JSON response
                        if (jsonNode.has("message")) {
                            errorMessage = jsonNode.get("message").asText();
                        }
                        
                        // Use the full response body as details
                        errorDetails = otpResponse.getBody().toString();
                        
                    } catch (Exception e) {
                        // If JSON parsing fails, use the raw response body
                        errorDetails = otpResponse.getBody().toString();
                    }
                }
                
                return ResponseEntity.status(otpResponse.getStatusCode()).body(new ApiResponse<>(
                        false,
                        otpResponse.getStatusCode().value(),
                        errorMessage,
                        null,
                        LocalDateTime.now()
                ));
            }

            attendanceScanService.recordScanCheckOut();

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Scan Check-Out recorded successfully",
                    null,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            // Handle JSON parsing errors for OTP response
            if (e instanceof RuntimeException) {
                throw e; // Let GlobalException handle it
            }
            throw new RuntimeException("Failed to process check-out: " + e.getMessage(), e);
        }
    }

    @PostMapping("/check_in_scan")
    @Operation(summary = "Record scan check-in with location", description = "Records check-in attendance with GPS location data and scan key")
    public ResponseEntity<ApiResponse<String>> recordScanCheckInWithLocation(
            @RequestBody LocationRequest locationrequest,
            @RequestParam("scan_key") String scanKey
    ) throws Exception {
        System.out.println("request " + locationrequest);
        attendanceScanService.recordScanCheckIn(locationrequest, scanKey);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Scan Check-In recorded successfully",
                null,
                LocalDateTime.now()
        ));
    }

    @PostMapping("/check_out_scan")
    @Operation(summary = "Record scan check-out with location", description = "Records check-out attendance with GPS location data and scan key")
    public ResponseEntity<ApiResponse<String>> recordScanCheckOutWithLocation(
            @RequestBody LocationRequest locationrequest,
            @RequestParam("scan_key") String scanKey
    ) throws Exception {
        attendanceScanService.recordScanCheckOut(locationrequest, scanKey);
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Scan Check-Out recorded successfully",
                null,
                LocalDateTime.now()
        ));
    }

    @GetMapping("/AttendenceByUser_present")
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

//    @GetMapping("/attendance/{id}")
//    @Operation(summary = "Get attendance by ID", description = "Retrieves a specific attendance record by its ID")
//    public ResponseEntity<ApiResponse<AttendanceSummary>> getAttendanceById(@PathVariable("id") Long id) {
//        AttendanceSummary attendanceSummary = attendanceService.getAttendanceById(id);
//        return new ResponseEntity<>(new ApiResponse<>(
//                true,
//                HttpStatus.OK.value(),
//                "Get Attendance by Id  successfully",
//                attendanceSummary,
//                LocalDateTime.now()
//        ), HttpStatus.OK);
//    }

//    @GetMapping("/AttendenceByUser")
//    @Operation(summary = "Get paginated attendance by user", description = "Retrieves paginated attendance records for the logged-in user within a date range")
//    public ResponseEntity<ApiResponse<List<NewAttendanceSummary>>> getAllAttendenceByUser(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
//                                                                                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
//                                                                                               @RequestParam(defaultValue = "0") int page,
//                                                                                               @RequestParam(defaultValue = "10") int size,
//                                                                                               @RequestParam(defaultValue = "DESC") String sortDirection) {
//        List<NewAttendanceSummary> attendanceSummary = attendanceReportService.getFirstAndLastScansByUsers(
//                startDate, endDate, page, size, sortDirection);
//        return new ResponseEntity<>(new ApiResponse<>(
//                true,
//                HttpStatus.OK.value(),
//                "Get All Attendance  successfully",
//                attendanceSummary,
//                LocalDateTime.now()
//        ), HttpStatus.OK);
//    }
}
