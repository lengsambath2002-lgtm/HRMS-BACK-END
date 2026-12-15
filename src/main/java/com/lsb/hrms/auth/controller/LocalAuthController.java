package com.lsb.hrms.auth.controller;

import com.lsb.hrms.auth.service.SignupService;
import com.lsb.hrms.auth.service.AccountAdminService;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.employee.model.KosignUserDTO;
import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.platform.service.SignupApprovalService;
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
    private final com.lsb.hrms.employee.service.ProfileService profileService;
    private final com.lsb.hrms.auth.service.AuthenticatorService authenticatorService;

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

    @PostMapping("/auth/totp/verify")
    @Operation(summary = "Finish signing in with an authenticator app code (after the password or Google)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> totpVerify(@RequestBody Map<String, String> body) {
        return ok("Signed in successfully.", authService.loginWithTotp(body.get("userId"), body.get("useInttId"), body.get("code")));
    }

    // Signed in: the platform admin's own authenticator app
    @GetMapping("/auth/totp")
    @Operation(summary = "Whether my authenticator app is on")
    public ResponseEntity<ApiResponse<Map<String, Object>>> totpStatus() {
        return ok("OK", authenticatorService.status());
    }

    @PostMapping("/auth/totp/setup")
    @Operation(summary = "Start setting up an authenticator app: returns the secret and the otpauth link for a QR code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> totpSetup() {
        return ok("Scan the QR code with your authenticator app.", authenticatorService.setup());
    }

    @PostMapping("/auth/totp/enable")
    @Operation(summary = "Turn the authenticator app on with a first code from it")
    public ResponseEntity<ApiResponse<Map<String, Object>>> totpEnable(@RequestBody Map<String, String> body) {
        return ok("Authenticator app turned on.", authenticatorService.enable(body.get("code")));
    }

    @PostMapping("/auth/totp/disable")
    @Operation(summary = "Turn the authenticator app off with a current code from it")
    public ResponseEntity<ApiResponse<Map<String, Object>>> totpDisable(@RequestBody Map<String, String> body) {
        return ok("Authenticator app turned off.", authenticatorService.disable(body.get("code")));
    }

    @PostMapping("/auth/google")
    @Operation(summary = "Sign in with a Google ID token (the Google account's email must belong to an active HRMS account)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> google(@RequestBody Map<String, String> body) {
        return ok("Signed in successfully.", authService.loginWithGoogle(body.get("idToken"), body.get("useInttId")));
    }

    @PostMapping("/auth/forgot-password")
    @Operation(summary = "Email a password-reset code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> forgotPassword(@RequestBody Map<String, String> body) {
        return ok("If this account exists, we sent a code to its email.", authService.sendOtp(body.get("userId"), body.get("useInttId"), LocalAuthService.PURPOSE_RESET));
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

    @GetMapping("/auth/users/{userId}")
    @Operation(summary = "Account detail (signed in; masked email unless the caller is HR)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> user(@PathVariable String userId,
            @RequestParam(name = "useInttId", required = false) String useInttId) {
        return ok("OK", accountAdminService.accountDetail(userId, useInttId));
    }

    /** Bare boolean: can this ID sign in? Signed in: yourself, or HR about their own company. */
    @GetMapping("/empl/account/{userId}")
    @Operation(summary = "Whether the ID has an active account")
    public ResponseEntity<Boolean> isActiveAccount(@PathVariable String userId,
            @RequestParam(name = "useInttId", required = false) String useInttId) {
        return ResponseEntity.ok(accountAdminService.isActiveAccount(userId, useInttId));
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

    // HR actions always apply to the signed-in HR admin's own company.

    @GetMapping("/auth/list-users")
    @Operation(summary = "[HR] Accounts and sign-up requests of my company (isUsed = N means pending)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listUsers() {
        return ok("OK", accountAdminService.listAccounts());
    }

    @PostMapping("/auth/approve-request")
    @Operation(summary = "[HR] Approve a sign-up request in one step: create the employee and issue a temporary password",
            description = "Body: the employee details (KosignUserDTO). Both happen or neither does.")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveRequest(@RequestBody KosignUserDTO employee) throws Exception {
        return ok("User approved.", signupApprovalService.approve(employee));
    }

    @PostMapping("/auth/approve-requests")
    @Operation(summary = "[HR] Approve several sign-up requests in one call",
            description = "Body: array of the same employee details as POST /auth/approve-request. Each item is approved on its own "
                    + "(own transaction, same checks); the reply lists {id, ok, error, result} per item in the same order. "
                    + "Only pending requests can be approved; a login ID sent twice is approved once (the repeat: ok false, \"Duplicate.\").")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> approveRequests(@RequestBody List<KosignUserDTO> employees) {
        com.lsb.hrms.common.response.BatchResults.requireSize(employees);
        accountAdminService.assertHrAdmin();
        // The same login ID twice: only the first is approved, the repeat is reported as a duplicate.
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<Map<String, Object>> results = com.lsb.hrms.common.response.BatchResults.run(
                employees, KosignUserDTO::getUserId, e -> {
                    String key = e.getUserId() == null ? "" : e.getUserId().trim().toLowerCase(java.util.Locale.ROOT);
                    if (!key.isEmpty() && !seen.add(key)) throw new IllegalArgumentException("Duplicate.");
                    return signupApprovalService.approve(e);
                });
        return ok(com.lsb.hrms.common.response.BatchResults.okCount(results) + " of " + results.size() + " approved.", results);
    }

    @PostMapping("/auth/admin/reset-password/{userId}")
    @Operation(summary = "[HR] Issue a temporary password (also unlocks the account)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminResetPassword(@PathVariable String userId) {
        return ok("Temporary password issued.", accountAdminService.adminResetPassword(userId));
    }

    @DeleteMapping("/auth/remove-request/{userId}")
    @Operation(summary = "[HR] Reject a sign-up request or remove an account's access")
    public ResponseEntity<ApiResponse<Void>> removeRequest(@PathVariable String userId) {
        accountAdminService.removeRequest(userId);
        return ok("Request removed.", null);
    }

    @DeleteMapping("/auth/remove-auth/{userId}")
    @Operation(summary = "[HR] Disable sign-in for an account")
    public ResponseEntity<ApiResponse<Void>> removeAuth(@PathVariable String userId) {
        accountAdminService.removeAuth(userId);
        return ok("Sign-in disabled.", null);
    }

    @GetMapping("/auth/lock-account")
    @Operation(summary = "[HR] Locked accounts of my company")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> lockedAccounts() {
        return ok("OK", accountAdminService.lockedAccounts());
    }

    @DeleteMapping("/auth/reset-lock/{userId}")
    @Operation(summary = "[HR] Unlock an account")
    public ResponseEntity<ApiResponse<Void>> resetLock(@PathVariable String userId) {
        accountAdminService.resetLock(userId);
        return ok("Account unlocked.", null);
    }

    @PostMapping("/auth/reset-locks")
    @Operation(summary = "[HR] Unlock several accounts in one call",
            description = "Body: array of user IDs, e.g. [\"a.user\", \"b.user\"]. Each is unlocked like DELETE /auth/reset-lock/{userId}; "
                    + "the reply lists {id, ok, error} per ID in the same order.")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> resetLocks(@RequestBody List<String> userIds) {
        com.lsb.hrms.common.response.BatchResults.requireSize(userIds);
        accountAdminService.assertHrAdmin();
        List<Map<String, Object>> results = com.lsb.hrms.common.response.BatchResults.run(userIds, id -> id, id -> {
            if (id.isBlank()) throw new IllegalArgumentException("Empty user ID.");
            accountAdminService.resetLock(id);
            return null;
        });
        return ok(com.lsb.hrms.common.response.BatchResults.okCount(results) + " of " + results.size() + " unlocked.", results);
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
