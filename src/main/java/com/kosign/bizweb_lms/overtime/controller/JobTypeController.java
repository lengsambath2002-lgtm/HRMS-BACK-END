package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.overtime.service.JobTypeService;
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

/** The company's job types and their overtime rules (Overtime operations). */
@RestController
@RequestMapping("/v1/job-types")
@RequiredArgsConstructor
@Tag(name = "Job types")
public class JobTypeController {

    private final JobTypeService jobTypes;

    @GetMapping
    @Operation(summary = "Job types with monthly limit, weekend/holiday maximum, default and headcount")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        return ok(jobTypes.list(), "OK");
    }

    @PostMapping
    @Operation(summary = "Add: { name, monthlyLimitHours, weekendMaxHours, isDefault? }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> create(@RequestBody Map<String, Object> body) {
        return ok(jobTypes.save(null, body), "Job type added.");
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change: { name, monthlyLimitHours, weekendMaxHours, isDefault?, applyToCurrent? }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(jobTypes.save(id, body), "Job type saved.");
    }

    @PutMapping("/{id}/default")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> makeDefault(@PathVariable Long id) {
        return ok(jobTypes.setDefault(id), "New employees will get this job type.");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> delete(@PathVariable Long id) {
        return ok(jobTypes.delete(id), "Job type deleted.");
    }

    @GetMapping("/people")
    @Operation(summary = "Active people with their job type code")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> people() {
        return ok(jobTypes.people(), "OK");
    }

    @PutMapping("/assign")
    @Operation(summary = "Put people on a job type: { code, userIds }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assign(@RequestBody Map<String, Object> body) {
        Object ids = body.get("userIds");
        Object code = body.get("code");
        return ok(jobTypes.assign(code == null ? null : code.toString(), ids instanceof Collection<?> c ? c : null), "Job type updated.");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String msg) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), msg, payload, LocalDateTime.now()));
    }
}
