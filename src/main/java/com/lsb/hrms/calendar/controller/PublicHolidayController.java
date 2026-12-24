package com.lsb.hrms.calendar.controller;

import com.lsb.hrms.calendar.model.Public_Holiday;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.calendar.service.PublicHolidayService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/public_holidays")
@RequiredArgsConstructor
public class PublicHolidayController {
    private final PublicHolidayService publicHolidayService;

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
        } catch (RestClientException | IllegalStateException e) {
            // Calendarific could not be reached or answered oddly. Its error text holds the request URL with
            // the API key, so neither the reply nor the log carries it: only the kind of error and the status.
            String status = e instanceof HttpStatusCodeException h ? " " + h.getStatusCode().value() : "";
            log.warn("Holiday sync for {} failed: {}{}", year, e.getClass().getSimpleName(), status);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new ApiResponse<>(
                    false,
                    HttpStatus.BAD_GATEWAY.value(),
                    "Could not get the holidays from the holiday calendar. Try again later.",
                    null,
                    LocalDateTime.now()));
        }
        // anything else (e.g. no permission: 403) goes to the global error handler
    }
}
