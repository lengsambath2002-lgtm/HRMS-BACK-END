package com.kosign.bizweb_lms.summary.controller;

import com.kosign.bizweb_lms.attendance.service.AttendanceReportService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kosign.bizweb_lms.notification.dto.AnnouncementResponseDto;
import com.kosign.bizweb_lms.attendance.dto.AttendancePenaltyProjection;
import com.kosign.bizweb_lms.employee.dto.ManageUserSummary;
import com.kosign.bizweb_lms.overtime.dto.OvertimeBalanceResponseDto;
import com.kosign.bizweb_lms.auth.dto.OtpConfirmRequest;
import com.kosign.bizweb_lms.summary.dto.SummaryDTO;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.notification.service.AnnouncementService;
import com.kosign.bizweb_lms.attendance.service.AttendanceService;
import com.kosign.bizweb_lms.employee.service.ManageUserSevice;
import com.kosign.bizweb_lms.overtime.service.OvertimeBalanceService;
import com.kosign.bizweb_lms.summary.service.SummaryService;
import com.kosign.bizweb_lms.employee.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/summary")
@RequiredArgsConstructor
public class UserSummaryController {
    private final SummaryService summaryService;
    private final UserService userService;
    private final ManageUserSevice manageUserSevice;
    private final OvertimeBalanceService overtimeBalanceService;
    private final AnnouncementService announcementService;
    private final AttendanceReportService attendanceReportService;

    @GetMapping
    @Operation(
        summary = "Get employee summary by year",
        description = "Retrieves summary information for the logged-in employee for the specified year. " +
                     "Returns leave balances (by year) and attendance count (total days for that year)."
    )
    public ResponseEntity<ApiResponse<SummaryDTO>> getSummaryByEmployee(
            @Parameter(description = "Year to get summary for (e.g. 2026)", required = true, example = "2026")
            @RequestParam("year") int year
    ) {
        try {
            SummaryDTO summaryDTO = summaryService.getSummaryByUser(year);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get user summary successfully",
                    summaryDTO,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get user summary: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/overtime_balance")
    @Operation(summary = "Get overtime balance by month and year", description = "Returns overtime balance for the logged-in user for the selected month and year. Returns null if no balance record exists for the specified month/year.")
    public ResponseEntity<ApiResponse<OvertimeBalanceResponseDto>> getOvertimeBalance(
            @RequestParam("month") int month,
            @RequestParam("year") int year) {
        try {
            OvertimeBalanceResponseDto dto = overtimeBalanceService.getOvertimeBalanceByMonthYear(month, year);
            if (dto == null) {
                return ResponseEntity.ok(new ApiResponse<>(
                        false,
                        HttpStatus.OK.value(),
                        "Not found",
                        null,
                        LocalDateTime.now()));
            }
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get overtime balance successfully",
                    dto,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to get overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/announcements")
    @Operation(
            summary = "Get active announcements (paginated)",
            description = "Retrieves active announcements for the logged-in user's organization with pagination support. Returns announcements ordered by pinned status (pinned first) and creation date (newest first)."
    )
    public ResponseEntity<ApiResponse<Page<AnnouncementResponseDto>>> getAnnouncements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "DESC") String sortDirection) {
        try {
            Sort sort = sortDirection.equalsIgnoreCase("ASC") 
                    ? Sort.by("isPinned").descending().and(Sort.by("createdAt").ascending())
                    : Sort.by("isPinned").descending().and(Sort.by("createdAt").descending());
            Pageable pageable = PageRequest.of(page, size, sort);
            
            Page<AnnouncementResponseDto> announcements = announcementService.getActiveAnnouncements(pageable);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get announcements successfully",
                    announcements,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get announcements: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/announcements/all")
    @Operation(
            summary = "Get all active announcements (non-paginated)",
            description = "Retrieves all active announcements for the logged-in user's organization without pagination. Returns announcements ordered by pinned status (pinned first) and creation date (newest first)."
    )
    public ResponseEntity<ApiResponse<List<AnnouncementResponseDto>>> getAllAnnouncements() {
        try {
            List<AnnouncementResponseDto> announcements = announcementService.getActiveAnnouncements();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all announcements successfully",
                    announcements,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get all announcements: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/logInUser")
    @Operation(summary = "Get logged-in user", description = "Retrieves the currently logged-in user information")
    public ResponseEntity<ApiResponse<User>> getLogInUsers(){
        try {
            User userLogin = userService.getLoggedInUser();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get user login successfully",
                    userLogin,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get user login: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/getManagerApprover")
    @Operation(summary = "Get user with managers", description = "Retrieves the logged-in user along with their assigned managers")
    public ResponseEntity<ApiResponse<ManageUserSummary>> getLogInUserAssignee(
            @RequestParam(name = "requestType", required = false) String requestType){
        try {
            ManageUserSummary userLogin = manageUserSevice.getUserLogInWithManagersDto(requestType);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get user with manager successfully",
                    userLogin,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get user with manager : " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/positions")
    @Operation(summary = "Get all positions", description = "Retrieves a list of all available positions in the system")
    public ResponseEntity<ApiResponse<List<String>>> getAllPositions() {
        try {
            List<String> positions = userService.getAllPositions();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all positions successfully",
                    positions,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get positions: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/attendance-penalty")
    @Operation(summary = "Get attendance penalty",
            description = "Calculates annual leave penalty based on late check-ins, early check-outs and missed scans within a date range")
    public ResponseEntity<ApiResponse<List<AttendancePenaltyProjection>>> getAttendancePenalty(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        List<AttendancePenaltyProjection> result = attendanceReportService.getAttendancePenalty(startDate, endDate);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get attendance penalty successfully",
                result,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PutMapping("/delete-auth")
    @Operation(summary = "Delete user authentication", description = "Deletes user authentication credentials using OTP confirmation")
    public ResponseEntity<ApiResponse<String>> deleteAuth(@RequestBody OtpConfirmRequest otpConfirmRequest) throws Exception {
        try {
            ResponseEntity<?> response = userService.deleteAuth(otpConfirmRequest);
            
            if (response.getStatusCode().is2xxSuccessful()) {
                return ResponseEntity.ok(new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Auth deletion successful",
                        null,
                        LocalDateTime.now()
                ));
            } else {
                // Handle non-2xx responses from the external API
                String errorMessage = "Auth deletion failed";
                String errorDetails = "Unknown error from external API";
                
                if (response.getBody() != null) {
                    try {
                        // Parse the JSON response to extract the actual error message
                        ObjectMapper objectMapper = new ObjectMapper();
                        JsonNode jsonNode = objectMapper.readTree(response.getBody().toString());
                        
                        // Extract the message field from the JSON response
                        if (jsonNode.has("message")) {
                            errorMessage = jsonNode.get("message").asText();
                        }
                        
                        // Use the full response body as details
                        errorDetails = response.getBody().toString();
                        
                    } catch (Exception e) {
                        // If JSON parsing fails, use the raw response body
                        errorDetails = response.getBody().toString();
                    }
                }
                
                return ResponseEntity.status(response.getStatusCode()).body(new ApiResponse<>(
                        false,
                        response.getStatusCode().value(),
                        errorMessage,
                        null,
                        LocalDateTime.now()
                ));
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Error deleting auth: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }


}
