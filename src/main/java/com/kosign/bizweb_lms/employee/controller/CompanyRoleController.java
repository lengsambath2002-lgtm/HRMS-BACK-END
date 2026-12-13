package com.kosign.bizweb_lms.employee.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Roles defined by the signed-in user's company. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Company roles")
public class CompanyRoleController {

    private final RoleService roleService;

    @GetMapping("/admin/roles")
    @Operation(summary = "Roles of my company, with member counts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        return ok("OK", roleService.list());
    }

    @GetMapping("/admin/roles/permissions")
    @Operation(summary = "Permissions a role can be given")
    public ResponseEntity<ApiResponse<List<Map<String, String>>>> permissions() {
        return ok("OK", roleService.permissionCatalog());
    }

    @PostMapping("/admin/roles")
    @Operation(summary = "Create a role: name, description, baseRole (USER/MANAGER_ADMIN/HR_ADMIN/CEO), permissions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ok("Role created.", roleService.create(body));
    }

    @PutMapping("/admin/roles/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok("Role updated.", roleService.update(id, body));
    }

    @DeleteMapping("/admin/roles/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        roleService.delete(id);
        return ok("Role deleted.", null);
    }

    @GetMapping("/admin/roles/admins")
    @Operation(summary = "HR admins of my company")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> admins() {
        return ok("OK", roleService.admins());
    }

    @PostMapping("/admin/roles/admins/{loginId}")
    @Operation(summary = "Make an employee an HR admin")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> addAdmin(@PathVariable String loginId) {
        return ok("Admin added.", roleService.addAdmin(loginId));
    }

    @DeleteMapping("/admin/roles/admins/{loginId}")
    @Operation(summary = "Take HR admin rights away (the company keeps at least one HR admin)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> removeAdmin(@PathVariable String loginId) {
        return ok("Admin removed.", roleService.removeAdmin(loginId));
    }

    @GetMapping("/v1/me/access")
    @Operation(summary = "My role and permissions (which management menus to show)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> myAccess() {
        return ok("OK", roleService.myAccess());
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
