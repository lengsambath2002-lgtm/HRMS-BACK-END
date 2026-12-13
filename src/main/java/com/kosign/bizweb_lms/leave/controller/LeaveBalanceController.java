package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.leave.dto.SubordinateLeaveBalance;
import com.kosign.bizweb_lms.leave.dto.UpdateLeaveBalanceRequest;
import com.kosign.bizweb_lms.employee.dto.UserUpdateInfoDTO;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.leave.service.LeaveBalanceService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/leave_balance")
@RequiredArgsConstructor
public class LeaveBalanceController {
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;

    private final LeaveBalanceService leaveBalanceService;

    @PostMapping("/assign/leave_type/{userId}")
    @Operation(summary = "Assign leave type to user", description = "Assigns leave balance types and default values to a specific user")
    public ResponseEntity<?> assignLeaveTypeByUserId(@PathVariable("userId") Long userId, @RequestBody Map<String, Double> leaveTypeDefaults){
        roleService.requirePermission("leave.policy");
        try {
            leaveBalanceService.assignLeaveBalanceToUser(userId,leaveTypeDefaults);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Assign leave_type to each user successfully",
                    null,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to assign leave_type to each user",
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @GetMapping("/get/all/leave_balance")
    @Operation(summary = "Get all leave balances", description = "Retrieves all leave balances for all users in the system")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAllLeaveBalance(){
        try {
            List<Map<String, Object>> leaveBalances=  leaveBalanceService.getAllLeaveBalances();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all leave_balance successfully",
                    leaveBalances,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get all leave_balance" + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @GetMapping("/get/leave_balance_detail")
    @Operation(summary = "Get All Leave Balance (Subordinate)")
    public ResponseEntity<ApiResponse<List<SubordinateLeaveBalance>>> getAllLeaveBalanceDetail(
            @RequestParam("filter_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate filter_date,
            @RequestParam(name="page", defaultValue = "0") int page,
            @RequestParam(name="size", defaultValue = "10") int size,
            @RequestParam(name="sortDirection", defaultValue = "ASC") String sortDirection,
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD
    ) {
        try {
            List<SubordinateLeaveBalance> leaveBalance= leaveBalanceService.getAllLeaveBalanceAndSubordinates(
                    filter_date, page, size, sortDirection,dvsn_CD);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "✅ fetched all leave balance and subordinates successfully ",
                    leaveBalance,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            // Return error response
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "❌ Failed to fetch all leave balance and subordinates : " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @GetMapping("/get/leave_balance/{userId}")
    @Operation(summary = "Get leave balance by user ID", description = "Retrieves leave balance information for a specific user")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getLeaveBalanceByUserId(@PathVariable("userId") Long userId){
        try {
            Map<String, Object> leaveBalances=  leaveBalanceService.getLeaveBalancesByUser(userId);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get  leave_balance successfully",
                    leaveBalances,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get  leave_balance" + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @PostMapping("/initialize/leave_type")
    @Operation(summary = "Initialize leave types", description = "Initializes default leave types in the system")
    public ResponseEntity<ApiResponse<Void>> initialLeaveType() {
        roleService.requirePermission("leave.policy");
        try {
            leaveBalanceService.initializeLeaveTypes();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Leave type initialized successfully ",
                    null,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            // Return error response
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to initialize leave type: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }
    @PostMapping("/initialize/period")
    @Operation(summary = "Generate leave balances for a period", description = "{ startDate, endDate } (YYYY-MM-DD, same year). Days can be used inside the period and expire after the end date.")
    public ResponseEntity<ApiResponse<Integer>> initialLeavePeriod(@RequestBody java.util.Map<String, String> body) {
        roleService.requirePermission("leave.policy");
        java.time.LocalDate from, until;
        try {
            from = java.time.LocalDate.parse(body.getOrDefault("startDate", ""));
            until = java.time.LocalDate.parse(body.getOrDefault("endDate", ""));
        } catch (Exception e) {
            throw new com.kosign.bizweb_lms.common.exception.AuthException(HttpStatus.BAD_REQUEST, "Choose a start date and an expiry date.");
        }
        try {
            int n = leaveBalanceService.initialLeaveBalancePeriod(from, until);
            return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Leave balances generated.", n, LocalDateTime.now()));
        } catch (IllegalArgumentException e) {
            throw new com.kosign.bizweb_lms.common.exception.AuthException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PostMapping("/initialize/leave_balance/{year}")
    @Operation(summary = "Initialize leave balance by year", description = "Initializes leave balances for all users for a specific year")
    public ResponseEntity<ApiResponse<Void>> initialLeaveBalance(@PathVariable int year) {
        roleService.requirePermission("leave.policy");
        try {
            leaveBalanceService.initialLeaveBalance(year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Leave balance initialized successfully ",
                    null,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            // Return error response
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to initialize leave balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @PutMapping("/update/leave_balance/{userId}")
    @Operation(summary = "Update user information", description = "Updates user information including leave balance details")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateUserInformation(
            @PathVariable Long userId,
            @RequestBody UserUpdateInfoDTO updateDTO
            ) {
        roleService.requirePermission("leave.policy");

        try {
            // Process update and get response
            Map<String, Object> updatedUserData = leaveBalanceService.updateUserInformation(userId, updateDTO);

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "User information updated successfully!",
                    updatedUserData,
                    LocalDateTime.now()
            ));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(
                    false,
                HttpStatus.BAD_REQUEST.value(),
                    "Error: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to update user: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @PutMapping("/update/annual_leave_balance")
    @Operation(summary = "Update annual leave balance for multiple users", description = "Updates annual leave balance for users by their login IDs and returns detailed leave balance information")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> updateAnnualLeaveBalance(
            @RequestParam("login_id") List<String> loginId,
            @RequestParam("annual_leave_balance") Double annualLeaveBalance
    ) {
        roleService.requirePermission("leave.policy");
        try {
            List<Map<String, Object>> updatedUserDetails = leaveBalanceService.updateAnnualLeaveBalance(loginId, annualLeaveBalance);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Annual leave balance updated successfully for " + updatedUserDetails.size() + " users",
                    updatedUserDetails,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to update annual leave balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @DeleteMapping("/delete/leave_balance")
    @Operation(
            summary = "Delete leave balance by year",
            description = "Deletes all leave balance records for the given year")
    public ResponseEntity<ApiResponse<?>> deleteLeaveBalance(
            @RequestParam("year") int year
    ) throws Exception {
        roleService.requirePermission("leave.policy");
        leaveBalanceService.removeLeaveBalance(year);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Delete leave balance successfully!",
                null,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PutMapping("/update/user/{userId}/leave_balance")
    @Operation(
            summary = "Update user leave balance",
            description = "Updates leave balance for a specific user. Can update multiple leave types at once. Year is optional (defaults to current year). " +
                    "Valid leave type IDs can be retrieved from GET /leave/leave_types endpoint. " +
                    "Common leave types: ANNUAL_LEAVE, SICK_LEAVE, SPECIAL_LEAVE, MATERNITY_LEAVE, WORK_RELATED_LEAVE")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateUserLeaveBalance(
            @PathVariable("userId") Long userId,
            @RequestBody UpdateLeaveBalanceRequest request
    ) {
        roleService.requirePermission("leave.policy");
        try {
            if (request.getLeaveTypeBalances() == null || request.getLeaveTypeBalances().isEmpty()) {
                return ResponseEntity.badRequest().body(new ApiResponse<>(
                        false,
                        HttpStatus.BAD_REQUEST.value(),
                        "Leave type balances cannot be empty",
                        null,
                        LocalDateTime.now()
                ));
            }

            Map<String, Object> updatedLeaveBalance = leaveBalanceService.updateLeaveBalanceForUser(
                    userId,
                    request.getLeaveTypeBalances(),
                    request.getYear()
            );

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Leave balance updated successfully",
                    updatedLeaveBalance,
                    LocalDateTime.now()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(
                    false,
                    HttpStatus.BAD_REQUEST.value(),
                    "Error: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to update leave balance: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

}
