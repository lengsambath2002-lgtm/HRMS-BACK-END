package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CompanySettings;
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
    private final com.kosign.bizweb_lms.leave.repository.LeaveRepository leaveRepository;
    private final com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository leaveBalanceRepository;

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
        companySettings.updateLeaveTypeDetails(orgId, leaveTypeId, text(body.get("name")), text(body.get("description")));
        companySettings.saveLeaveSetting(orgId, leaveTypeId, days, enabled);
        return ok("Leave type updated.", companySettings.leaveSettings(orgId));
    }

    @PostMapping("/admin/leave-types")
    @Operation(summary = "Add a leave type of my company's own: { name, description, defaultBalanceDay }")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> create(@RequestBody Map<String, Object> body) {
        String orgId = roleService.requirePermission("leave.policy").getOrganization().getId();
        Double days = body.get("defaultBalanceDay") == null ? null : Double.valueOf(body.get("defaultBalanceDay").toString());
        companySettings.createLeaveType(orgId, text(body.get("name")), text(body.get("description")), days);
        return ok("Leave type added.", companySettings.leaveSettings(orgId));
    }

    @DeleteMapping("/admin/leave-types/{leaveTypeId}")
    @Operation(summary = "Delete a leave type my company added (only while nothing uses it)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> delete(@PathVariable String leaveTypeId) {
        String orgId = roleService.requirePermission("leave.policy").getOrganization().getId();
        long uses = leaveRepository.countByLeaveType_Id(leaveTypeId) + leaveBalanceRepository.countByLeaveType_Id(leaveTypeId);
        companySettings.deleteLeaveType(orgId, leaveTypeId, uses);
        return ok("Leave type deleted.", companySettings.leaveSettings(orgId));
    }

    private static String text(Object o) {
        return o == null ? null : o.toString();
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
