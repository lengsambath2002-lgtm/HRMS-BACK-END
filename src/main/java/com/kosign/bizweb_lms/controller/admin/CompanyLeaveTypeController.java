package com.kosign.bizweb_lms.controller.admin;

import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.role.RoleService;
import com.kosign.bizweb_lms.tenant.CompanySettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** The signed-in company's leave types: which it offers and the yearly days for new employees. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Company leave types")
public class CompanyLeaveTypeController {

    private final CompanySettings companySettings;
    private final RoleService roleService;

    @GetMapping("/admin/leave-types")
    @Operation(summary = "Leave types of my company with their yearly days and on/off")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        String orgId = roleService.requirePermission("leave.policy").getOrganization().getId();
        return ok("OK", companySettings.leaveSettings(orgId));
    }

    @PutMapping("/admin/leave-types/{leaveTypeId}")
    @Operation(summary = "Set my company's days (defaultBalanceDay) and/or enabled for a leave type")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> update(@PathVariable String leaveTypeId,
                                                                         @RequestBody Map<String, Object> body) {
        String orgId = roleService.requirePermission("leave.policy").getOrganization().getId();
        Double days = body.get("defaultBalanceDay") == null ? null : Double.valueOf(body.get("defaultBalanceDay").toString());
        Boolean enabled = body.get("enabled") == null ? null : Boolean.valueOf(body.get("enabled").toString());
        companySettings.saveLeaveSetting(orgId, leaveTypeId, days, enabled);
        return ok("Leave type updated.", companySettings.leaveSettings(orgId));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
