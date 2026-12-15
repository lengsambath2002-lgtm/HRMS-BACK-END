package com.lsb.hrms.platform.controller;

import com.lsb.hrms.auth.service.AccountAdminService;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.platform.service.PlatformAdminService;
import com.lsb.hrms.auth.service.SetupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** First-run setup (public) and platform-admin management (platform admins only). */
@RestController
@RequiredArgsConstructor
@Tag(name = "Platform admins and first-run setup")
public class PlatformAdminController {

    private final SetupService setupService;
    private final PlatformAdminService platformAdminService;
    private final AccountAdminService accountAdminService;

    @GetMapping("/v1/setup/status")
    @Operation(summary = "Whether first-run setup is still needed (no platform admin exists yet)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setupStatus() {
        return ok("OK", setupService.status());
    }

    @PostMapping("/v1/setup")
    @Operation(summary = "First-run setup: create the platform's company and first platform admin. "
            + "Body: setupCode (from the server log), companyName, userId, flnm, eml, password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setup(@RequestBody Map<String, String> body) {
        return ok("Setup complete. You can sign in now.", setupService.complete(body));
    }

    @GetMapping("/platform/admins")
    @Operation(summary = "List platform admins")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list() {
        return ok("OK", platformAdminService.list());
    }

    @PostMapping("/platform/admins")
    @Operation(summary = "Make an existing account a platform admin. Body: orgId, userId")
    public ResponseEntity<ApiResponse<Map<String, Object>>> grant(@RequestBody Map<String, String> body) {
        return ok("Platform admin added.", platformAdminService.grant(body.get("orgId"), body.get("userId")));
    }

    @DeleteMapping("/platform/admins/{orgId}/{userId}")
    @Operation(summary = "Remove platform admin rights (at least one platform admin always remains)")
    public ResponseEntity<ApiResponse<Void>> revoke(@PathVariable String orgId, @PathVariable String userId) {
        platformAdminService.revoke(orgId, userId);
        return ok("Platform admin removed.", null);
    }

    @PostMapping("/platform/companies/{orgId}/users/{userId}/reset-password")
    @Operation(summary = "Email a temporary password to a user of any company (e.g. a locked-out HR admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resetPassword(@PathVariable String orgId, @PathVariable String userId,
                                                                      @RequestBody(required = false) Map<String, String> body) {
        return ok("A temporary password was emailed.",
                accountAdminService.platformResetPassword(orgId, userId, body == null ? null : body.get("reason")));
    }

    @GetMapping("/platform/admins/lookup")
    @Operation(summary = "Who a login ID in a company belongs to (check before making them a platform admin)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> lookup(@RequestParam String orgId, @RequestParam String userId) {
        return ok("OK", platformAdminService.lookup(orgId, userId));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
