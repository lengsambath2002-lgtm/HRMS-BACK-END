package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.overtime.dto.InitializeOvertimeBalanceRequest;
import com.kosign.bizweb_lms.overtime.dto.OvertimeBalanceResponseDto;
import com.kosign.bizweb_lms.overtime.dto.OvertimeBalanceYearSummaryResponseDto;
import com.kosign.bizweb_lms.overtime.dto.OvertimeBalanceYearSummarySimpleDto;
import com.kosign.bizweb_lms.overtime.dto.UpdateJobTypeRequest;
import com.kosign.bizweb_lms.overtime.dto.UpdateOvertimeBalanceRequest;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.overtime.service.OvertimeBalanceService;
import com.kosign.bizweb_lms.overtime.service.OverTimeRequestService;
import com.kosign.bizweb_lms.employee.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/admin/overtime_balance")
@RequiredArgsConstructor
public class OvertimeBalanceController {
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;

    private final OvertimeBalanceService overtimeBalanceService;
    private final OverTimeRequestService overTimeRequestService;
    private final UserRepository userRepository;
    private final UserService userService;
    private final com.kosign.bizweb_lms.overtime.repository.OvertimeBalanceRepository overtimeBalanceRepository;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;

    @GetMapping("/missing")
    @Operation(summary = "Employees with no record in a started month: { started, missing: [names] }")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> missing(@RequestParam int year, @RequestParam int month) {
        roleService.requirePermission("overtime.policy");
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", overtimeBalanceService.missing(year, month), LocalDateTime.now()));
    }

    @DeleteMapping("/{year}/{month}")
    @Operation(summary = "Delete the company's overtime balances for a month (to start the month again)")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> deleteMonth(@PathVariable int year, @PathVariable int month) {
        roleService.requirePermission("overtime.policy");
        var rows = overtimeBalanceRepository.findByYearAndMonthAndUser_Organization_Id(year, month, currentCompany.id());
        if (rows.isEmpty()) throw new com.kosign.bizweb_lms.common.exception.AuthException(HttpStatus.NOT_FOUND, "That month has not been started.");
        overtimeBalanceRepository.deleteAll(rows);
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Overtime balances deleted.",
                java.util.Map.of("deleted", rows.size()), LocalDateTime.now()));
    }

    @GetMapping
    @Operation(
            summary = "Get overtime balance by month and year",
            description = "Returns overtime balance for the logged-in user for the selected month and year. Returns null if no balance record exists for the specified month/year. Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests, not stored in the database."
    )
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
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/user/{loginId}")
    @Operation(
            summary = "Get overtime balance by user (loginId) and month/year",
            description = "Admin: returns overtime balance for a user by loginId for the selected month and year. Returns null if no balance record exists for the specified month/year. Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests, not stored in the database."
    )
    public ResponseEntity<ApiResponse<OvertimeBalanceResponseDto>> getOvertimeBalanceByUser(
            @PathVariable String loginId,
            @RequestParam("month") int month,
            @RequestParam("year") int year) {
        try {
            OvertimeBalanceResponseDto dto = overtimeBalanceService.getOvertimeBalanceByLoginIdAndMonthYear(loginId, month, year);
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
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PostMapping("/initialize/{year}")
    @Operation(
            summary = "Initialize overtime balance by year",
            description = "Creates overtime_balance rows for all users for each month (1–12) of the given year. Uses each user's job type for monthly limit. Only stores monthly_limit_hours; hoursUsed and sessionCount are calculated dynamically from approved overtime requests. Skips existing rows."
    )
    public ResponseEntity<ApiResponse<Integer>> initializeOvertimeBalance(@PathVariable int year) {
        roleService.requirePermission("overtime.policy");
        try {
            int created = overtimeBalanceService.initializeOvertimeBalanceByYear(year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Overtime balance initialized successfully. Records created: " + created,
                    created,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to initialize overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PostMapping("/initialize")
    @Operation(
            summary = "Initialize overtime balance (month/year + job type limits)",
            description = "Creates overtime_balance rows for all users in the logged-in admin's organization. You can select a specific month and year, and optionally override monthly_limit_hours per job type (limitsByJobType). Organization is automatically determined from the logged-in admin user. Only stores monthly_limit_hours; hoursUsed and sessionCount are calculated dynamically from approved overtime requests. Skips existing rows."
    )
    public ResponseEntity<ApiResponse<Integer>> initializeOvertimeBalanceByRequest(
            @RequestBody InitializeOvertimeBalanceRequest request
    ) {
        roleService.requirePermission("overtime.policy");
        try {
            int created = overtimeBalanceService.initializeOvertimeBalance(request);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Overtime balance initialized successfully. Records created: " + created,
                    created,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to initialize overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PutMapping("/user/{loginId}/job-type")
    @Operation(summary = "Update user job type", description = "Updates the user's job type (a code from /v1/job-types). Also updates monthly_limit_hours for current and future months in overtime_balance for that user.")
    public ResponseEntity<ApiResponse<User>> updateJobType(
            @PathVariable String loginId,
            @RequestBody UpdateJobTypeRequest request) {
        roleService.requirePermission("overtime.policy");
        try {
            User user = overtimeBalanceService.updateJobType(loginId, request);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Job type updated successfully",
                    user,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to update job type: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PutMapping("/user/{loginId}")
    @Operation(
            summary = "Update overtime balance monthly limit for employee",
            description = "HR can manually update the monthly limit hours for an employee. Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests and cannot be manually updated. If the balance record doesn't exist, it will be created."
    )
    public ResponseEntity<ApiResponse<OvertimeBalanceResponseDto>> updateOvertimeBalance(
            @PathVariable String loginId,
            @RequestBody UpdateOvertimeBalanceRequest request) {
        roleService.requirePermission("overtime.policy");
        try {
            OvertimeBalanceResponseDto updated = overtimeBalanceService.updateOvertimeBalance(loginId, request);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Overtime balance updated successfully",
                    updated,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to update overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PostMapping("/sync/user/{loginId}")
    @Operation(
            summary = "Sync approved overtime requests to balance",
            description = "Ensures overtime_balance records exist for approved overtime requests within a date range. Creates balance records with monthly limits if they don't exist. Note: hoursUsed and sessionCount are always calculated dynamically from overtime requests, so this sync only ensures balance records exist for storing monthly limits. Only works for users in the logged-in admin's organization."
    )
    public ResponseEntity<ApiResponse<Integer>> syncOvertimeToBalance(
            @PathVariable String loginId,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        roleService.requirePermission("overtime.policy");
        try {
            // Look the employee up inside the signed-in admin's company only
            User user = userRepository.findByLoginIdAndOrganization_Id(loginId,
                            userService.getLoggedInUser().getOrganization() != null
                                    ? userService.getLoggedInUser().getOrganization().getId() : null)
                    .orElseThrow(() -> new NotFoundExceptionClass("User not found for loginId: " + loginId));
            
            // Verify user belongs to admin's organization
            User loggedInUser = userService.getLoggedInUser();
            if (loggedInUser.getOrganization() == null || user.getOrganization() == null ||
                    !loggedInUser.getOrganization().getId().equals(user.getOrganization().getId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(
                        false,
                        HttpStatus.FORBIDDEN.value(),
                        "User does not belong to your organization.",
                        null,
                        LocalDateTime.now()));
            }
            
            int synced = overTimeRequestService.syncApprovedOvertimeToBalance(user, startDate, endDate);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Synced " + synced + " approved overtime requests to balance",
                    synced,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to sync overtime to balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/users")
    @Operation(
            summary = "Get all users overtime balance by month and year",
            description = "Returns overtime balance for all users in the logged-in admin's organization for the selected month and year. Only includes users that have balance records for the specified month/year. Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests."
    )
    public ResponseEntity<ApiResponse<List<OvertimeBalanceResponseDto>>> getAllUsersOvertimeBalance(
            @RequestParam("month") int month,
            @RequestParam("year") int year) {
        try {
            List<OvertimeBalanceResponseDto> balances = overtimeBalanceService.getAllUsersOvertimeBalanceByMonthYear(month, year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all users overtime balance successfully",
                    balances,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get all users overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/year/{year}")
    @Operation(
            summary = "Get overtime balance year summary",
            description = "Returns a summary for the given year showing overtime balance totals per user. Each user shows their total hours used and total sessions across all months in the year. Only includes users that have overtime data."
    )
    public ResponseEntity<ApiResponse<OvertimeBalanceYearSummarySimpleDto>> getOvertimeBalanceYearSummary(
            @PathVariable int year) {
        try {
            OvertimeBalanceYearSummarySimpleDto summary = overtimeBalanceService.getOvertimeBalanceYearSummary(year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get overtime balance year summary successfully",
                    summary,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get overtime balance year summary: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/user/{loginId}/year/{year}")
    @Operation(
            summary = "Get user overtime balance by loginId and year",
            description = "Returns overtime balance for a user by loginId for months that have balance records in the given year. Only includes months where balance records exist. Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests."
    )
    public ResponseEntity<ApiResponse<List<OvertimeBalanceResponseDto>>> getUserOvertimeBalanceByYear(
            @PathVariable String loginId,
            @PathVariable int year) {
        try {
            List<OvertimeBalanceResponseDto> balances = overtimeBalanceService.getUserOvertimeBalanceByYear(loginId, year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get user overtime balance by year successfully",
                    balances,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get user overtime balance by year: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }
}
