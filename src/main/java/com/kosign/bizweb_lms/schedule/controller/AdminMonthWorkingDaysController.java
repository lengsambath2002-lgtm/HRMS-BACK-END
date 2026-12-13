package com.kosign.bizweb_lms.schedule.controller;

import com.kosign.bizweb_lms.schedule.dto.MonthWorkingDaysBatchRequestDto;
import com.kosign.bizweb_lms.schedule.dto.MonthWorkingDaysDto;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.schedule.service.MonthWorkingDaysService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/admin/month-working-days")
@RequiredArgsConstructor
@Tag(name = "Admin - Month Working Days", description = "Manage number of working days per month for salary/overtime calculations")
public class AdminMonthWorkingDaysController {
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;

    private final MonthWorkingDaysService monthWorkingDaysService;

    @GetMapping
    @Operation(summary = "List all month working days", description = "Returns all configured month working days, ordered by year desc, month desc")
    public ResponseEntity<ApiResponse<List<MonthWorkingDaysDto>>> getAll() {
        List<MonthWorkingDaysDto> list = monthWorkingDaysService.getAll();
        return ResponseEntity.ok(new ApiResponse<>(
                true, HttpStatus.OK.value(), "OK", list, LocalDateTime.now()));
    }

    @GetMapping("/year/{year}")
    @Operation(summary = "List by year", description = "Returns working days configuration for each month of the given year")
    public ResponseEntity<ApiResponse<List<MonthWorkingDaysDto>>> getByYear(@PathVariable int year) {
        List<MonthWorkingDaysDto> list = monthWorkingDaysService.getByYear(year);
        return ResponseEntity.ok(new ApiResponse<>(
                true, HttpStatus.OK.value(), "OK", list, LocalDateTime.now()));
    }

    @GetMapping("/year/{year}/month/{month}")
    @Operation(summary = "Get by year and month", description = "Returns working days for a specific month (or 404)")
    public ResponseEntity<ApiResponse<MonthWorkingDaysDto>> getByYearAndMonth(
            @PathVariable int year, @PathVariable int month) {
        return monthWorkingDaysService.getByYearAndMonth(year, month)
                .map(dto -> ResponseEntity.ok(new ApiResponse<>(
                        true, HttpStatus.OK.value(), "OK", dto, LocalDateTime.now())))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiResponse<>(
                        false, HttpStatus.NOT_FOUND.value(), "Not found", null, LocalDateTime.now())));
    }

    @PutMapping("/year/{year}/month/{month}")
    @Operation(summary = "Create or update (single month)", description = "Set working days for one month. Working days must be 1-31.")
    public ResponseEntity<ApiResponse<MonthWorkingDaysDto>> createOrUpdate(
            @PathVariable int year,
            @PathVariable int month,
            @RequestParam("workingDays") int workingDays) {
        roleService.requirePermission("overtime.policy");
        try {
            MonthWorkingDaysDto dto = monthWorkingDaysService.createOrUpdate(year, month, workingDays);
            return ResponseEntity.ok(new ApiResponse<>(
                    true, HttpStatus.OK.value(), "Saved", dto, LocalDateTime.now()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(
                    false, HttpStatus.BAD_REQUEST.value(), e.getMessage(), null, LocalDateTime.now()));
        }
    }

    @PutMapping("/batch")
    @Operation(
            summary = "Create or update by year with multiple months",
            description = "Submit one year and multiple month + workingDays entries. Example body: { \"year\": 2025, \"months\": [ { \"month\": 1, \"workingDays\": 22 }, { \"month\": 2, \"workingDays\": 20 } ] }"
    )
    public ResponseEntity<ApiResponse<List<MonthWorkingDaysDto>>> createOrUpdateBatch(
            @RequestBody MonthWorkingDaysBatchRequestDto request) {
        roleService.requirePermission("overtime.policy");
        try {
            if (request.getYear() == null) {
                return ResponseEntity.badRequest().body(new ApiResponse<>(
                        false, HttpStatus.BAD_REQUEST.value(), "year is required", null, LocalDateTime.now()));
            }
            List<MonthWorkingDaysDto> list = monthWorkingDaysService.createOrUpdateBatch(request.getYear(), request.getMonths());
            return ResponseEntity.ok(new ApiResponse<>(
                    true, HttpStatus.OK.value(), "Saved", list, LocalDateTime.now()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(
                    false, HttpStatus.BAD_REQUEST.value(), e.getMessage(), null, LocalDateTime.now()));
        }
    }

    @DeleteMapping("/year/{year}/month/{month}")
    @Operation(summary = "Delete", description = "Remove working days configuration for a month (reverts to default 22)")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable int year, @PathVariable int month) {
        roleService.requirePermission("overtime.policy");
        monthWorkingDaysService.delete(year, month);
        return ResponseEntity.ok(new ApiResponse<>(
                true, HttpStatus.OK.value(), "Deleted", null, LocalDateTime.now()));
    }
}
