package com.kosign.bizweb_lms.calendar.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.calendar.service.CalendarService;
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

    @GetMapping("/events")
    @Operation(summary = "Events between from and to (yyyy-MM-dd, to exclusive) that I may see")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> events(@RequestParam String from, @RequestParam String to) {
        return ok(calendar.list(from, to), "OK");
    }

    @GetMapping("/events/{id}")
    @Operation(summary = "One event")
    public ResponseEntity<ApiResponse<Map<String, Object>>> event(@PathVariable Long id) {
        return ok(calendar.get(id), "OK");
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
