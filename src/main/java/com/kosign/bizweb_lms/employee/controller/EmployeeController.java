package com.kosign.bizweb_lms.employee.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.EmployeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Employee management for HR admins (always limited to their own company). */
@RestController
@RequestMapping("/admin/employees")
@RequiredArgsConstructor
@Tag(name = "Employee management")
public class EmployeeController {

    private final EmployeeService employeeService;

    @GetMapping
    @Operation(summary = "List employees (q = search text, status = Y/N, departmentId)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list(@RequestParam(required = false) String q,
                                                                       @RequestParam(required = false) String status,
                                                                       @RequestParam(required = false) Long departmentId) {
        return ok("OK", employeeService.list(q, status, departmentId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> detail(@PathVariable Long id) {
        return ok("OK", employeeService.detail(id));
    }

    @PostMapping
    @Operation(summary = "Add an employee; a login is created and a temporary password emailed")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok("Employee added.", employeeService.create(body));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok("Employee updated.", employeeService.update(id, body));
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deactivate(@PathVariable Long id) {
        return ok("Employee deactivated.", employeeService.setActive(id, false));
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> activate(@PathVariable Long id) {
        return ok("Employee reactivated.", employeeService.setActive(id, true));
    }

    @PostMapping("/{id}/login")
    @Operation(summary = "Create a login with a temporary password for an employee that has none")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createLogin(@PathVariable Long id) {
        return ok("Login created.", employeeService.createLogin(id));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
