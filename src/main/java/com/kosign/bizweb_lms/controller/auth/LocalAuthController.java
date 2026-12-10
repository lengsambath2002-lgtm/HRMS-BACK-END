package com.kosign.bizweb_lms.controller.auth;

import com.kosign.bizweb_lms.exception.AuthException;
import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.auth.LocalAuthService;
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
 * HRMS's own auth API. The paths and payload field names match the BizWeb API the frontend
 * used before, so the frontend only needed its base URL changed.
 * All paths are under the servlet context path, e.g. POST /api/v1/auth/credentials.
 */
@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Local login, OTP, password reset, sign-up requests and HR approval")
public class LocalAuthController {

    private final LocalAuthService authService;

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
        return ok("Your request has been sent to HR for approval.", authService.register(body));
    }

    @GetMapping("/auth/departments/{orgId}")
    @Operation(summary = "Departments for the sign-up form")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> departments(@PathVariable String orgId) {
        return ok("OK", authService.departments(orgId));
    }

    @GetMapping("/auth/users/{userId}/{orgId}")
    @Operation(summary = "Account detail (masked email unless the caller is HR)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> user(@PathVariable String userId, @PathVariable String orgId) {
        return ok("OK", authService.accountDetail(userId, orgId));
    }

    /** Bare boolean: can this ID sign in? */
    @GetMapping("/empl/account/{userId}/{orgId}")
    @Operation(summary = "Whether the ID has an active account")
    public ResponseEntity<Boolean> isActiveAccount(@PathVariable String userId, @PathVariable String orgId) {
        return ResponseEntity.ok(authService.isActiveAccount(userId, orgId));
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

    @GetMapping("/auth/list-users/{appId}/{orgId}")
    @Operation(summary = "[HR] Accounts and sign-up requests (isUsed = N means pending)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUsers(@PathVariable String appId, @PathVariable String orgId) {
        return ok("OK", authService.listAccounts(orgId));
    }

    @DeleteMapping("/auth/approve/{userId}/{appId}/{orgId}")
    @Operation(summary = "[HR] Approve a sign-up request and issue a temporary password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approve(@PathVariable String userId, @PathVariable String appId, @PathVariable String orgId) {
        return ok("User approved.", authService.approve(userId, orgId));
    }

    @PostMapping("/auth/admin/reset-password/{userId}/{orgId}")
    @Operation(summary = "[HR] Issue a temporary password (also unlocks the account)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminResetPassword(@PathVariable String userId, @PathVariable String orgId) {
        return ok("Temporary password issued.", authService.adminResetPassword(userId, orgId));
    }

    @DeleteMapping("/auth/remove-request/{userId}/{appId}/{orgId}")
    @Operation(summary = "[HR] Reject a sign-up request or remove an account's access")
    public ResponseEntity<ApiResponse<Void>> removeRequest(@PathVariable String userId, @PathVariable String appId, @PathVariable String orgId) {
        authService.removeRequest(userId, orgId);
        return ok("Request removed.", null);
    }

    @DeleteMapping("/auth/remove-auth/{userId}/{orgId}")
    @Operation(summary = "[HR] Disable sign-in for an account")
    public ResponseEntity<ApiResponse<Void>> removeAuth(@PathVariable String userId, @PathVariable String orgId) {
        authService.removeAuth(userId, orgId);
        return ok("Sign-in disabled.", null);
    }

    @GetMapping("/auth/lock-account/{appId}/{orgId}")
    @Operation(summary = "[HR] Locked accounts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> lockedAccounts(@PathVariable String appId, @PathVariable String orgId) {
        return ok("OK", authService.lockedAccounts(orgId));
    }

    @DeleteMapping("/auth/reset-lock/{userId}/{orgId}")
    @Operation(summary = "[HR] Unlock an account")
    public ResponseEntity<ApiResponse<Void>> resetLock(@PathVariable String userId, @PathVariable String orgId) {
        authService.resetLock(userId, orgId);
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
