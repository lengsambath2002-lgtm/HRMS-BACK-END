package com.kosign.bizweb_lms.schedule.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.schedule.service.WorkScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Which work schedule each person follows (attendance operations). */
@RestController
@RequestMapping("/v1/schedules")
@RequiredArgsConstructor
@Tag(name = "Work schedules")
public class WorkScheduleController {

    private final WorkScheduleService schedules;
    private final com.kosign.bizweb_lms.schedule.service.ScheduleKindService kinds;

    @GetMapping("/kinds")
    @Operation(summary = "Kinds of schedule: { id, name, basis FULL_TIME|PART_TIME, schedules }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> kinds() {
        return ok(kinds.list(), "OK");
    }

    @PostMapping("/kinds")
    @Operation(summary = "Add a kind: { name, basis }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> addKind(@RequestBody Map<String, Object> body) {
        return ok(kinds.save(null, body), "Kind added.");
    }

    @PutMapping("/kinds/{id}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> updateKind(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(kinds.save(id, body), "Kind saved.");
    }

    @DeleteMapping("/kinds/{id}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> deleteKind(@PathVariable Long id) {
        return ok(kinds.delete(id), "Kind deleted.");
    }

    @GetMapping
    @Operation(summary = "Schedules with headcount and the company default")
    public ResponseEntity<ApiResponse<Map<String, Object>>> overview() {
        return ok(schedules.overview(), "OK");
    }

    @GetMapping("/people")
    @Operation(summary = "Active people with their schedule")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> people() {
        return ok(schedules.people(), "OK");
    }

    @PutMapping("/assign")
    @Operation(summary = "Put people on a schedule: { scheduleId, userIds }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assign(@RequestBody Map<String, Object> body) {
        Object sid = body.get("scheduleId");
        Long scheduleId = sid == null || sid.toString().isBlank() ? null : Long.valueOf(sid.toString());
        Object ids = body.get("userIds");
        return ok(schedules.assign(scheduleId, ids instanceof Collection<?> c ? c : null), "Schedule updated.");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String message) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
