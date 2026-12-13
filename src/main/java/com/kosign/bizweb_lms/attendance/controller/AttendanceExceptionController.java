package com.kosign.bizweb_lms.attendance.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.attendance.service.AttendanceExceptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Attendance exceptions (attendance operations): days a person is excused from attendance checks. */
@RestController
@RequestMapping("/v1/attendance-exceptions")
@RequiredArgsConstructor
@Tag(name = "Attendance exceptions")
public class AttendanceExceptionController {

    private final AttendanceExceptionService service;

    @GetMapping
    @Operation(summary = "The company's exceptions, newest first")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        return ok(service.list(), "OK");
    }

    @PostMapping
    @Operation(summary = "Add an exception for one or more people: { userIds, startDate, endDate, reason }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> create(@RequestBody Map<String, Object> body) {
        List<Map<String, Object>> made = service.create(body);
        return ok(made, made.size() == 1 ? "Exception added." : "Exception added for " + made.size() + " people.");
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ok(service.update(id, body), "Exception saved.");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable long id) {
        service.delete(id);
        return ok(null, "Exception deleted.");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String msg) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), msg, payload, LocalDateTime.now()));
    }
}
