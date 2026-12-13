package com.kosign.bizweb_lms.policy.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.policy.service.CompanyPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/** Company policy documents: everyone reads the published ones; "policies.manage" writes and publishes. */
@RestController
@RequestMapping("/v1/policies")
@RequiredArgsConstructor
@Tag(name = "Company policies")
public class CompanyPolicyController {

    private final CompanyPolicyService service;

    @GetMapping
    @Operation(summary = "{ canManage, policies[] }: published ones, plus drafts for those who manage policies")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list() {
        return ok(service.list(), "OK");
    }

    @PostMapping
    @Operation(summary = "Add a policy: { title, category, summary, content (Markdown), effectiveDate, status DRAFT|PUBLISHED }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok(service.save(null, body), "Policy saved.");
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(service.save(id, body), "Policy saved.");
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        service.delete(id);
        return ok(null, "Policy deleted.");
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String msg) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), msg, payload, LocalDateTime.now()));
    }
}
