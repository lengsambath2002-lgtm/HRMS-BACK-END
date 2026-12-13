package com.kosign.bizweb_lms.auth.controller;

import com.kosign.bizweb_lms.auth.service.SignupService;
import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.model.KosignUserDTO;
import com.kosign.bizweb_lms.auth.service.LocalAuthService;
import com.kosign.bizweb_lms.platform.service.SignupApprovalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * HRMS auth API: sign-in, OTP, password reset, sign-up requests and HR approval.
 * All paths are under the servlet context path, e.g. POST /api/v1/auth/credentials.
 */
@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Local login, OTP, password reset, sign-up requests and HR approval")
public class LocalAuthController {

    private final LocalAuthService authService;

    private final SignupService signupService;

    private final AccountAdminService accountAdminService;
    private final SignupApprovalService signupApprovalService;
    private final com.kosign.bizweb_lms.device.service.DeviceService deviceService;
    private final com.kosign.bizweb_lms.employee.service.ProfileService profileService;

    // ---------------------------------------------------------------- public

    @PostMapping("/auth/credentials")
    @Operation(summary = "Sign in with ID (or email) and password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> credentials(@RequestBody Map<String, String> body) {
        Map<String, Object> payload = authService.loginWithPassword(body.get("userId"), body.get("password"), body.get("useInttId"));
        boolean mustChange = Boolean.TRUE.equals(payload.get("mustChangePassword"));
        return ok(mustChange ? "Please set a new password." : "Signed in successfully.", payload);
    }

    @PostMapping("/auth/send-otp")
    @Operation(summary = "Email a sign-in / verification code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendOtp(@RequestBody Map<String, String> body) {
        return ok("Verification code sent.", authService.sendOtp(body.get("userId"), body.get("useInttId"), LocalAuthService.PURPOSE_LOGIN));
    }

    @PostMapping("/auth/verify")
    @Operation(summary = "Sign in with an emailed code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verify(@RequestBody Map<String, String> body) {
        String code = body.get("otpCode") != null ? body.get("otpCode") : body.get("optCode");
        return ok("Signed in successfully.", authService.loginWithOtp(body.get("userId"), body.get("useInttId"), code));
    }

    @PostMapping("/auth/google")
    @Operation(summary = "Sign in with a Google ID token (the Google account's email must belong to an active HRMS account)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> google(@RequestBody Map<String, String> body) {
        return ok("Signed in successfully.", authService.loginWithGoogle(body.get("idToken"), body.get("useInttId")));
    }

    @PostMapping("/auth/forgot-password")
    @Operation(summary = "Email a password-reset code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPassword(@RequestBody Map<String, String> body) {
        return ok("Password reset code sent.", authService.sendOtp(body.get("userId"), body.get("useInttId"), LocalAuthService.PURPOSE_RESET));
    }

    /** Returns the bare value {@code true} on success (the frontend and attendance check rely on it). */
    @PostMapping("/auth/otp-confirm")
    @Operation(summary = "Check an emailed code")
    public ResponseEntity<Boolean> otpConfirm(@RequestBody Map<String, String> body) {
        authService.confirmOtp(body.get("userId"), body.get("useInttId"), body.get("otpCode"));
        return ResponseEntity.ok(true);
    }

    @PostMapping("/auth/reset-password")
    @Operation(summary = "Set a new password after a verified code or a temporary-password sign-in")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@RequestBody Map<String, String> body) {
        authService.resetPassword(body.get("userId"), body.get("useInttId"), body.get("newPassword"));
        return ok("Your password has been reset.", null);
    }

    @PostMapping("/auth/register")
    @Operation(summary = "Employee sign-up request (HR approves it in UMS)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> register(@RequestBody Map<String, String> body) {
        return ok("Your request has been sent to HR for approval.", signupService.register(body));
    }

    @GetMapping("/auth/register/check-id")
    @Operation(summary = "Sign-up form: is this ID free?")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkSignupId(@RequestParam String id,
                                                                          @RequestParam(required = false) String companyCode) {
        return ok("OK", signupService.checkSignupId(id, companyCode));
    }

    @PostMapping("/auth/register/send-code")
    @Operation(summary = "Sign-up form: email a code to verify the email (companyCode, eml, flnm)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendSignupCode(@RequestBody Map<String, String> body) {
        return ok("We sent a code to your email.", signupService.sendSignupEmailCode(body.get("companyCode"), body.get("eml"), body.get("flnm")));
    }

    @PostMapping("/auth/register/verify-email")
    @Operation(summary = "Sign-up form: check the emailed code; returns emailToken for /auth/register")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifySignupEmail(@RequestBody Map<String, String> body) {
        return ok("Email verified.", signupService.verifySignupEmail(body.get("companyCode"), body.get("eml"), body.get("code")));
    }

    @GetMapping("/auth/departments/{companyCode}")
    @Operation(summary = "Departments for the sign-up form, by company code (the code HR gives employees)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> departments(@PathVariable String companyCode) {
        return ok("OK", signupService.departmentsByCompanyCode(companyCode));
    }

    @GetMapping({"/auth/users/{userId}", "/auth/users/{userId}/{orgId}"})
    @Operation(summary = "Account detail (masked email unless the caller is HR)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> user(@PathVariable String userId,
            @PathVariable(required = false) String orgId,
            @RequestParam(name = "useInttId", required = false) String useInttId) {
        if (orgId == null) orgId = useInttId;
        return ok("OK", accountAdminService.accountDetail(userId, orgId));
    }

    /** Bare boolean: can this ID sign in? */
    @GetMapping({"/empl/account/{userId}", "/empl/account/{userId}/{orgId}"})
    @Operation(summary = "Whether the ID has an active account")
    public ResponseEntity<Boolean> isActiveAccount(@PathVariable String userId,
            @PathVariable(required = false) String orgId,
            @RequestParam(name = "useInttId", required = false) String useInttId) {
        if (orgId == null) orgId = useInttId;
        return ResponseEntity.ok(accountAdminService.isActiveAccount(userId, orgId));
    }

    // ---------------------------------------------------------- signed in

    @PutMapping("/auth/new-password")
    @Operation(summary = "Change own password after verifying an emailed code")
    public ResponseEntity<ApiResponse<Void>> newPassword(@RequestBody Map<String, String> body) {
        authService.changeOwnPassword(body.get("userId"), body.get("useInttId"), body.get("newPassword"));
        return ok("Password updated successfully.", null);
    }

    @GetMapping("/session")
    @Operation(summary = "Current session")
    public ResponseEntity<ApiResponse<Map<String, Object>>> session(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        return ok("OK", authService.currentSession(token));
    }

    /** Kept for the sign-in page, which posts the session after login. Nothing to store server-side. */
    @PostMapping("/session")
    public ResponseEntity<ApiResponse<Void>> saveSession() {
        return ok("OK", null);
    }

    // ------------------------------------------------------------- HR admin

    // HR actions always apply to the signed-in HR admin's own company. The long forms with
    // /{appId}/{orgId} are kept only so older clients keep working; those segments are ignored.

    @GetMapping({"/auth/list-users", "/auth/list-users/{appId}/{orgId}"})
    @Operation(summary = "[HR] Accounts and sign-up requests of my company (isUsed = N means pending)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUsers() {
        return ok("OK", accountAdminService.listAccounts());
    }

    @DeleteMapping({"/auth/approve/{userId}", "/auth/approve/{userId}/{appId}/{orgId}"})
    @Operation(summary = "[HR] Approve a sign-up request and issue a temporary password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approve(@PathVariable String userId) {
        return ok("User approved.", accountAdminService.approve(userId));
    }

    @PostMapping("/auth/approve-request")
    @Operation(summary = "[HR] Approve a sign-up request in one step: create the employee and issue a temporary password",
            description = "Body: the employee details (same as /admin/user_management/insert_user). Both happen or neither does.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveRequest(@RequestBody KosignUserDTO employee) throws Exception {
        return ok("User approved.", signupApprovalService.approve(employee));
    }

    @PostMapping({"/auth/admin/reset-password/{userId}", "/auth/admin/reset-password/{userId}/{orgId}"})
    @Operation(summary = "[HR] Issue a temporary password (also unlocks the account)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminResetPassword(@PathVariable String userId) {
        return ok("Temporary password issued.", accountAdminService.adminResetPassword(userId));
    }

    @DeleteMapping({"/auth/remove-request/{userId}", "/auth/remove-request/{userId}/{appId}/{orgId}"})
    @Operation(summary = "[HR] Reject a sign-up request or remove an account's access")
    public ResponseEntity<ApiResponse<Void>> removeRequest(@PathVariable String userId) {
        accountAdminService.removeRequest(userId);
        return ok("Request removed.", null);
    }

    @DeleteMapping({"/auth/remove-auth/{userId}", "/auth/remove-auth/{userId}/{orgId}"})
    @Operation(summary = "[HR] Disable sign-in for an account")
    public ResponseEntity<ApiResponse<Void>> removeAuth(@PathVariable String userId) {
        accountAdminService.removeAuth(userId);
        return ok("Sign-in disabled.", null);
    }

    @GetMapping("/auth/badge-counts")
    @Operation(summary = "[HR] Sidebar badge numbers in one call: sign-up requests, locked accounts, devices waiting")
    public ResponseEntity<ApiResponse<Map<String, Long>>> badgeCounts() {
        Map<String, Long> counts = new java.util.LinkedHashMap<>(accountAdminService.accountCounts()); // HR admins only
        counts.put("pendingDevices", deviceService.countPendingDeviceRequests());
        counts.put("pendingProfileChanges", profileService.pendingCount());
        return ok("OK", counts);
    }

    @GetMapping({"/auth/lock-account", "/auth/lock-account/{appId}/{orgId}"})
    @Operation(summary = "[HR] Locked accounts of my company")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> lockedAccounts() {
        return ok("OK", accountAdminService.lockedAccounts());
    }

    @DeleteMapping({"/auth/reset-lock/{userId}", "/auth/reset-lock/{userId}/{orgId}"})
    @Operation(summary = "[HR] Unlock an account")
    public ResponseEntity<ApiResponse<Void>> resetLock(@PathVariable String userId) {
        accountAdminService.resetLock(userId);
        return ok("Account unlocked.", null);
    }

    // -------------------------------------------------------------- errors

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthException(AuthException e) {
        return ResponseEntity.status(e.getStatus()).body(ApiResponse.<Void>builder()
                .status(false)
                .statusCode(e.getStatus().value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build());
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(ApiResponse.<T>builder()
                .status(true)
                .statusCode(HttpStatus.OK.value())
                .message(message)
                .payload(payload)
                .date(LocalDateTime.now())
                .build());
    }
}
