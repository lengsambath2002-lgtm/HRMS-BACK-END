package com.kosign.bizweb_lms.calendar.controller;

import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.calendar.service.PublicHolidayService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/public_holidays")
@RequiredArgsConstructor
public class PublicHolidayController {
    private final PublicHolidayService publicHolidayService;

    @GetMapping("/get/all/public_holiday")
    @Operation(summary = "Get all public holidays", description = "Retrieves all public holidays for Cambodia")
    public ResponseEntity<ApiResponse<List<Public_Holiday>>> getAllPublicHoliday() {
        try {
            List<Public_Holiday> publicHolidays = publicHolidayService.getAllCambodiaPublicHoliday();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all public holidays successfully",
                    publicHolidays,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to get public holidays: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PostMapping("/sync")
    @Operation(summary = "Sync public holidays by year (admin)", description = "Syncs Cambodia public holidays from Calendarific (aligned with timeanddate.com) for the selected year. Replaces existing entries for that year.")
    public ResponseEntity<ApiResponse<List<Public_Holiday>>> syncHolidaysForYear(@RequestParam int year) {
        try {
            if (year < 2000 || year > 2100) {
                return ResponseEntity.badRequest().body(new ApiResponse<>(
                        false,
                        HttpStatus.BAD_REQUEST.value(),
                        "Year must be between 2000 and 2100",
                        null,
                        LocalDateTime.now()));
            }
            List<Public_Holiday> synced = publicHolidayService.syncHolidaysForYear(year);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Synced " + synced.size() + " public holidays for year " + year,
                    synced,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Sync failed: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }
}
