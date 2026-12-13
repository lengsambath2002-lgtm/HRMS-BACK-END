package com.kosign.bizweb_lms.org.controller;

import com.kosign.bizweb_lms.leave.dto.SubordinateLeaveBalance;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.leave.service.LeaveBalanceService;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/subordinate" )
@RequiredArgsConstructor
public class SubordinateController {

    private final LeaveBalanceService leaveBalanceService;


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
                    filter_date, page, size, sortDirection, dvsn_CD);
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
}
