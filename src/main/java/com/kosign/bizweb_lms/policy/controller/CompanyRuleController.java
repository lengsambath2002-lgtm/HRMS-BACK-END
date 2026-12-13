package com.kosign.bizweb_lms.policy.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.policy.service.CompanyRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/** The company's leave, overtime and attendance rules (shown to everyone as policy documents). */
@RestController
@RequestMapping("/v1/rules")
@RequiredArgsConstructor
@Tag(name = "Company rules")
public class CompanyRuleController {

    private final CompanyRuleService service;
    private final com.kosign.bizweb_lms.attendance.service.AttendanceReminderService reminders;
    private final com.kosign.bizweb_lms.employee.service.RoleService roles;

    @GetMapping
    @Operation(summary = "{ leave, overtime, attendance, limits, canManage }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> all() {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", service.all(), LocalDateTime.now()));
    }

    @PutMapping("/{area}")
    @Operation(summary = "Save one area's rules (leave.policy / overtime.policy / attendance.policy)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> save(@PathVariable String area, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Policy saved.", service.save(area, body), LocalDateTime.now()));
    }

    @PostMapping("/attendance/reminders/run")
    @Operation(summary = "Send due check-in / check-out reminders now (attendance.policy). Each goes out at most once a day.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> runReminders() {
        var me = roles.requirePermission("attendance.policy");
        int sent = reminders.runAt(LocalDateTime.now(), me.getOrganization() == null ? "-" : me.getOrganization().getId());
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), sent + " reminder(s) sent.", Map.of("sent", sent), LocalDateTime.now()));
    }
}
