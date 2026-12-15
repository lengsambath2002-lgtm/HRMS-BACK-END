package com.lsb.hrms.overtime.controller;

import com.lsb.hrms.overtime.dto.InitializeOvertimeBalanceRequest;
import com.lsb.hrms.overtime.dto.OvertimeBalanceResponseDto;
import com.lsb.hrms.overtime.dto.UpdateOvertimeBalanceRequest;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.overtime.service.OvertimeBalanceService;
import com.lsb.hrms.overtime.service.OverTimeRequestService;
import com.lsb.hrms.employee.service.UserService;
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
    private final com.lsb.hrms.employee.service.RoleService roleService;

    private final OvertimeBalanceService overtimeBalanceService;
    private final OverTimeRequestService overTimeRequestService;
    private final UserRepository userRepository;
    private final UserService userService;
    private final com.lsb.hrms.overtime.repository.OvertimeBalanceRepository overtimeBalanceRepository;
    private final com.lsb.hrms.common.tenant.CurrentCompany currentCompany;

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
        if (rows.isEmpty()) throw new com.lsb.hrms.common.exception.AuthException(HttpStatus.NOT_FOUND, "That month has not been started.");
        overtimeBalanceRepository.deleteAll(rows);
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Overtime balances deleted.",
                java.util.Map.of("deleted", rows.size()), LocalDateTime.now()));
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
            return ResponseEntity.status(com.lsb.hrms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.lsb.hrms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to initialize overtime balance: " + e.getMessage(),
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
            return ResponseEntity.status(com.lsb.hrms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.lsb.hrms.common.exception.ApiErrors.statusOf(e).value(),
                    "Failed to update overtime balance: " + e.getMessage(),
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
        roleService.requirePermission("overtime.policy");
        try {
            List<OvertimeBalanceResponseDto> balances = overtimeBalanceService.getAllUsersOvertimeBalanceByMonthYear(month, year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all users overtime balance successfully",
                    balances,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(com.lsb.hrms.common.exception.ApiErrors.statusOf(e)).body(new ApiResponse<>(
                    false,
                    com.lsb.hrms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to get all users overtime balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

}
