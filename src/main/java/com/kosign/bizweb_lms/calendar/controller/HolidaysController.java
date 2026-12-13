package com.kosign.bizweb_lms.calendar.controller;

import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.calendar.service.HolidayService;
import com.kosign.bizweb_lms.calendar.service.PublicHolidayService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/holidays")
@RequiredArgsConstructor
public class HolidaysController {
    private final HolidayService holidayService;
    private final PublicHolidayService publicHolidayService;
    @GetMapping("/initialize")
    @Operation(summary = "Initialize holidays", description = "Initializes public holidays data from external source")
    public ResponseEntity<ApiResponse<String>> initializeHolidays() {

        try {
            holidayService.getPublicHolidays();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get holidays Initializer  successfully",
                    null,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Initializer holidays: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/get/all/holidays")
    @Operation(summary = "Get all holidays", description = "Retrieves all public holidays in the given date range")
    public ResponseEntity<ApiResponse<List<Public_Holiday>>> getAllHolidays(
            @RequestParam("start_date")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam("end_date")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate
    ) {

        try {
            List<Public_Holiday> holidays = publicHolidayService.getAllCambodiaPublicHolidayBetween(startDate, endDate);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all holidays  successfully",
                    holidays,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to get all holidays: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }



//    @GetMapping("/api/holidays")
//    public List<HolidayDto> getHolidays(@RequestParam int year) {
//        return holidayService.getPublicHolidays(year);
//    }
//


}
