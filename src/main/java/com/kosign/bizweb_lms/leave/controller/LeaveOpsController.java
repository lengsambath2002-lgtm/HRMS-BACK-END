package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.leave.service.LeaveOpsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/v1/leave-ops")
@RequiredArgsConstructor
@Tag(name = "Leave operations")
public class LeaveOpsController {

    private final LeaveOpsService leaveOps;

    @GetMapping("/balances")
    @Operation(summary = "Everyone's leave balances for a year, one entry per leave type the company offers")
    public ResponseEntity<ApiResponse<Map<String, Object>>> balances(@RequestParam(required = false) Integer year) {
        int y = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", leaveOps.balances(y), LocalDateTime.now()));
    }
}
