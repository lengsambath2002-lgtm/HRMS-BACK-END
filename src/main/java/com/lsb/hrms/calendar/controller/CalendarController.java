package com.lsb.hrms.calendar.controller;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.calendar.service.CalendarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** The company calendar: meetings, company events and company holidays. */
@RestController
@RequestMapping("/v1/calendar")
@RequiredArgsConstructor
@Tag(name = "Calendar")
public class CalendarController {

    private final CalendarService calendar;
    private final com.lsb.hrms.calendar.service.CalendarOverviewService overview;

    @GetMapping
    @Operation(summary = "The calendar page in one call: { events, holidays, teamLeave }",
            description = "from / to are the first and last day shown (YYYY-MM-DD, both inclusive). events = payload of "
                    + "GET /v1/calendar/events?from&to=<to + 1 day>, holidays = GET /holidays/get/all/holidays, teamLeave = "
                    + "GET /leave/get/all/leave/team/calendar (optional dvsn_CD). A part that fails is null.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> overview(
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @RequestParam(name = "dvsn_CD", required = false) String dvsnCd) {
        com.lsb.hrms.common.util.DateRanges.requireValid(from, to, "from", "to"); // at most 366 days
        return ok(overview.overview(from, to, dvsnCd), "OK");
    }

    @PostMapping("/events")
    @Operation(summary = "Create a meeting (anyone) or a company event / holiday (HR): type, title, description, location, "
            + "meetingLink, start, end, allDay, everyone, attendeeIds, unitIds")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok(calendar.create(body), "Saved.");
    }

    @PutMapping("/events/{id}")
    @Operation(summary = "Change an event (organiser or HR)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(calendar.update(id, body), "Saved.");
    }

    @DeleteMapping("/events/{id}")
    @Operation(summary = "Delete an event (organiser or HR)")
    public ResponseEntity<ApiResponse<Object>> delete(@PathVariable Long id) {
        calendar.delete(id);
        return ok(null, "Deleted.");
    }

    @GetMapping("/directory")
    @Operation(summary = "People and units of my company, to invite")
    public ResponseEntity<ApiResponse<Map<String, Object>>> directory() {
        return ok(calendar.directory(), "OK");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String message) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
