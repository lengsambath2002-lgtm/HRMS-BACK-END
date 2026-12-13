package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.common.security.JwtTokenUtils;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.auth.model.Auth;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.auth.model.AuthAccount;
import com.kosign.bizweb_lms.auth.model.OtpToken;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.auth.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.auth.repository.OtpTokenRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.auth.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * HRMS identity service: accounts, passwords, email OTP, account locking, sign-up requests
 * and HR approval, all stored in the HRMS database.
 */
@Service
@RequiredArgsConstructor
public class LocalAuthService {

    private static final Logger log = LoggerFactory.getLogger(LocalAuthService.class);

    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String SPECIALS = "!@#$%^&*";

    public static final String PURPOSE_LOGIN = "LOGIN";
    public static final String PURPOSE_RESET = "RESET_PASSWORD";

    private final AuthAccountRepository accountRepository;
    private final OtpTokenRepository otpRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.employee.service.RoleService> roleService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtTokenUtils jwtTokenUtils;
    private final EmailService emailService;
    private final GoogleIdTokenService googleIdTokenService;

    private final SecureRandom random = new SecureRandom();

    @Value("${app.auth.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${app.auth.otp-ttl-minutes:5}")
    private int otpTtlMinutes;

    @Value("${app.auth.otp-max-attempts:5}")
    private int otpMaxAttempts;

    @Value("${app.auth.otp-resend-seconds:30}")
    private int otpResendSeconds;

    @Value("${app.auth.password-change-window-minutes:15}")
    private int passwordChangeWindowMinutes;

    // ------------------------------------------------------------------ login

    /** Password login. The ID may be the login ID or the employee's email. */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> loginWithPassword(String loginId, String password, String orgId) {
        if (isBlank(loginId) || isBlank(password)) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "ID and password are required.");
        }
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Invalid ID or password."));
        assertCanSignIn(account);

        if (account.getPasswordHash() == null) {
            throw new AuthException(HttpStatus.BAD_REQUEST,
                    "No password has been set for this account yet. Use \"Forgot password\" to set one by email, or ask HR for a temporary password.");
        }
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            account.setFailedCount(account.getFailedCount() + 1);
            if (account.getFailedCount() >= maxFailedAttempts) {
                account.setLocked(true);
                accountRepository.save(account);
                throw new AuthException(HttpStatus.LOCKED,
                        "Your account is locked after " + maxFailedAttempts + " failed attempts. Reset your password by email or ask HR to unlock it.");
            }
            accountRepository.save(account);
            int left = maxFailedAttempts - account.getFailedCount();
            throw new AuthException(HttpStatus.UNAUTHORIZED,
                    "Invalid ID or password. " + left + " attempt" + (left == 1 ? "" : "s") + " left.");
        }

        User user = requireActiveEmployee(account);
        account.setFailedCount(0);

        if (account.isMustChangePassword()) {
            // Temporary password: allow one password change, but do not issue a session yet.
            account.setPasswordChangeAllowedUntil(LocalDateTime.now().plusMinutes(passwordChangeWindowMinutes));
            accountRepository.save(account);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("mustChangePassword", true);
            payload.put("userId", account.getUserId());
            payload.put("use_intt_id", account.getOrgId());
            return payload;
        }

        account.setLastLoginAt(LocalDateTime.now());
        accountRepository.save(account);
        return buildSession(account, user);
    }

    /**
     * Sign in with Google. The ID token is verified with Google (signature, issuer, expiry and our
     * client ID); its verified email must belong to exactly one active HRMS account. Google only
     * proves who the person is: the account must still be approved, enabled, unlocked, and in an
     * active company, exactly as for a password or email-code sign-in.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> loginWithGoogle(String idToken, String orgHint) {
        GoogleIdTokenService.GoogleIdentity google = googleIdTokenService.verify(idToken);

        List<AuthAccount> matches = accountRepository.findByEmailIgnoreCase(google.email()).stream()
                .filter(a -> !AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus()))
                .toList();
        boolean hinted = !isBlank(orgHint) && matches.stream().anyMatch(a -> a.getOrgId().equals(orgHint.trim()));
        if (matches.size() > 1 && !hinted) {
            // The email belongs to accounts in several companies: the person picks one, then the
            // client sends the same (still valid) Google token again with that company.
            Map<String, Object> choose = new LinkedHashMap<>();
            choose.put("chooseCompany", true);
            choose.put("email", google.email());
            choose.put("companies", matches.stream().map(a -> {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("orgId", a.getOrgId());
                c.put("companyName", organizationRepository.findById(a.getOrgId()).map(Organization::getName).orElse(a.getOrgId()));
                c.put("userId", a.getUserId());
                c.put("fullName", a.getFullName());
                c.put("pending", AuthAccount.STATUS_PENDING.equals(a.getRequestStatus()));
                return c;
            }).toList());
            return choose;
        }
        AuthAccount account = pickOne(matches, orgHint,
                "Several HRMS accounts use " + google.email() + ". Sign in with your ID instead.")
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND,
                        "No HRMS account uses " + google.email() + ". Sign in with your ID, or ask HR to register this email."));
        assertCanSignIn(account);
        assertGoogleDomainAllowed(account.getOrgId(), google.email());
        User user = requireActiveEmployee(account);

        account.setFailedCount(0);
        account.setLastLoginAt(LocalDateTime.now());
        accountRepository.save(account);
        log.info("Google sign-in: {} ({})", account.getUserId(), account.getOrgId());
        return buildSession(account, user);
    }

    /** The company may limit Google sign-in to its own email domains (company settings). */
    private void assertGoogleDomainAllowed(String orgId, String email) {
        List<String> domains = organizationRepository.findById(orgId)
                .map(Organization::getGoogleDomains)
                .map(LocalAuthService::splitDomains)
                .orElse(List.of());
        if (domains.isEmpty()) return;
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase(java.util.Locale.ROOT);
        if (!domains.contains(domain)) {
            throw new AuthException(HttpStatus.FORBIDDEN,
                    "Your company only allows Google accounts from " + String.join(", ", domains) + ".");
        }
    }

    /** "acme.com, @acme.kh" -> [acme.com, acme.kh] */
    public static List<String> splitDomains(String value) {
        if (value == null) return List.of();
        return java.util.Arrays.stream(value.split("[,\\s]+"))
                .map(d -> d.trim().toLowerCase(java.util.Locale.ROOT))
                .map(d -> d.startsWith("@") ? d.substring(1) : d)
                .filter(d -> !d.isEmpty())
                .distinct()
                .toList();
    }

    /** Sends a 6-digit code to the employee's email (login by OTP, attendance confirmation, password change). */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> sendOtp(String loginId, String orgId, String purpose) {
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "This user is not registered yet."));
        if (PURPOSE_RESET.equals(purpose)) {
            assertApprovedAndEnabled(account); // a locked account may still reset its password by email
        } else {
            assertCanSignIn(account);
        }
        if (isBlank(account.getEmail())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "No email address is registered for this account. Contact HR.");
        }

        issueCode(account.getUserId(), account.getOrgId(), purpose, account.getEmail(),
                nvl(account.getFullName(), account.getUserId()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", account.getUserId());
        payload.put("use_intt_id", account.getOrgId()); // lets the client keep the company for the next step
        payload.put("eml", maskEmail(account.getEmail()));
        payload.put("expiresInSeconds", otpTtlMinutes * 60);
        return payload;
    }

    /** Login with an emailed code (the "Login ID / OTP" tab and the header password-change flow). */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> loginWithOtp(String loginId, String orgId, String code) {
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "This user is not registered yet."));
        assertCanSignIn(account);
        consumeOtp(account, code);
        User user = requireActiveEmployee(account);
        account.setLastLoginAt(LocalDateTime.now());
        accountRepository.save(account);
        return buildSession(account, user);
    }

    /**
     * Checks an emailed code. Used by forgot-password (step 2), attendance check-in/out and
     * account deletion. A correct code opens a short window in which the password may be changed.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public void confirmOtp(String loginId, String orgId, String code) {
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "This user is not registered yet."));
        assertApprovedAndEnabled(account);
        consumeOtp(account, code);
    }

    private void consumeOtp(AuthAccount account, String code) {
        verifyCode(account.getUserId(), account.getOrgId(), code);
        account.setPasswordChangeAllowedUntil(LocalDateTime.now().plusMinutes(passwordChangeWindowMinutes));
        accountRepository.save(account);
    }

    /**
     * Emails a fresh 6-digit code. {@code key}/{@code scope} identify who it is for: a login ID and
     * its company, or an email address and "COMPANY_SIGNUP" during company registration.
     */
    public void issueCode(String key, String scope, String purpose, String email, String displayName) {
        otpRepository.findTopByUserIdAndOrgIdOrderByCreatedAtDesc(key, scope)
                .ifPresent(last -> {
                    long waited = Duration.between(last.getCreatedAt(), LocalDateTime.now()).getSeconds();
                    if (waited < otpResendSeconds) {
                        throw new AuthException(HttpStatus.TOO_MANY_REQUESTS,
                                "Please wait " + (otpResendSeconds - waited) + " seconds before requesting another code.");
                    }
                });

        String code = String.format("%06d", random.nextInt(1_000_000));
        otpRepository.invalidateAll(key, scope);
        otpRepository.save(OtpToken.builder()
                .userId(key)
                .orgId(scope)
                .codeHash(sha256(code))
                .purpose(purpose)
                .expiresAt(LocalDateTime.now().plusMinutes(otpTtlMinutes))
                .attempts(0)
                .used(false)
                .createdAt(LocalDateTime.now())
                .build());

        String subject = PURPOSE_RESET.equals(purpose) ? "CO-HR password reset code" : "CO-HR verification code";
        String body = "Hello " + displayName + ",\n\n"
                + "Your CO-HR verification code is: " + code + "\n\n"
                + "It expires in " + otpTtlMinutes + " minutes. If you did not request it, ignore this email.\n";
        try {
            emailService.sendEmail(email, subject, body);
        } catch (Exception e) {
            log.error("Failed to email a verification code ({}): {}", purpose, e.getMessage());
            throw new AuthException(HttpStatus.BAD_GATEWAY, "Could not send the verification email. Try again later or contact HR.");
        }
    }

    /** Checks the latest code for {@code key}/{@code scope}; throws with a user-facing message when it is wrong. */
    public void verifyCode(String key, String scope, String code) {
        if (isBlank(code)) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The verification code is required.");
        }
        OtpToken otp = otpRepository
                .findTopByUserIdAndOrgIdAndUsedFalseOrderByCreatedAtDesc(key, scope)
                .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "No active code. Request a new one."));
        if (otp.getExpiresAt().isBefore(LocalDateTime.now())) {
            otp.setUsed(true);
            otpRepository.save(otp);
            throw new AuthException(HttpStatus.BAD_REQUEST, "This code has expired. Request a new one.");
        }
        otp.setAttempts(otp.getAttempts() + 1);
        boolean matches = MessageDigest.isEqual(
                otp.getCodeHash().getBytes(StandardCharsets.UTF_8),
                sha256(code.trim()).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            if (otp.getAttempts() >= otpMaxAttempts) {
                otp.setUsed(true);
                otpRepository.save(otp);
                throw new AuthException(HttpStatus.BAD_REQUEST, "Too many incorrect codes. Request a new one.");
            }
            otpRepository.save(otp);
            throw new AuthException(HttpStatus.BAD_REQUEST, "The verification code is incorrect.");
        }
        otp.setUsed(true);
        otpRepository.save(otp);
    }

    // --------------------------------------------------------------- passwords

    /** Forgot password step 3 and forced change after a temporary password. Needs a verified code or temp-password login first. */
    @Transactional
    public void resetPassword(String loginId, String orgId, String newPassword) {
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "This user is not registered yet."));
        assertApprovedAndEnabled(account);
        applyNewPassword(account, newPassword);
    }

    /** Password change by a signed-in employee (header menu). Needs a verified code first. */
    @Transactional
    public void changeOwnPassword(String loginId, String orgId, String newPassword) {
        Auth principal = currentPrincipal()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        if (!account.getUserId().equals(principal.getUserId())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "You can only change your own password.");
        }
        applyNewPassword(account, newPassword);
    }

    private void applyNewPassword(AuthAccount account, String newPassword) {
        LocalDateTime allowedUntil = account.getPasswordChangeAllowedUntil();
        if (allowedUntil == null || allowedUntil.isBefore(LocalDateTime.now())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Verify the code sent to your email before setting a new password.");
        }
        validatePasswordStrength(newPassword);
        if (account.getPasswordHash() != null && passwordEncoder.matches(newPassword, account.getPasswordHash())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The new password must be different from the current one.");
        }
        account.setPasswordHash(passwordEncoder.encode(newPassword));
        account.setMustChangePassword(false);
        account.setFailedCount(0);
        account.setLocked(false);
        account.setPasswordChangeAllowedUntil(null);
        accountRepository.save(account);
        otpRepository.invalidateAll(account.getUserId(), account.getOrgId());
    }

    /** Same rules as the sign-in page: 6+ chars, upper, lower, digit and one of !@#$%^&*. */
    public static void validatePasswordStrength(String password) {
        if (password == null || password.length() < 6)
            throw new AuthException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters.");
        if (!password.chars().anyMatch(Character::isLowerCase))
            throw new AuthException(HttpStatus.BAD_REQUEST, "Password must include at least one lowercase letter.");
        if (!password.chars().anyMatch(Character::isUpperCase))
            throw new AuthException(HttpStatus.BAD_REQUEST, "Password must include at least one uppercase letter.");
        if (!password.chars().anyMatch(Character::isDigit))
            throw new AuthException(HttpStatus.BAD_REQUEST, "Password must include at least one number.");
        if (password.chars().noneMatch(c -> SPECIALS.indexOf(c) >= 0))
            throw new AuthException(HttpStatus.BAD_REQUEST, "Password must include at least one special character (!@#$%^&*).");
    }

    // ----------------------------------------------------------------- sign up

    /** Employee self sign-up. Creates a request that HR approves in UMS. */
    @Transactional
    public Map<String, Object> register(Map<String, String> body) {
        String userId = trim(body.get("userId"));
        String fullName = trim(body.get("flnm"));
        String email = trim(body.get("eml"));
        String phone = trim(body.get("clph_NO"));
        String deptCode = trim(body.get("dvsn_CD"));
        String position = trim(body.get("jbcl_NM"));
        String empNo = trim(body.get("emp_NO"));

        if (isBlank(userId) || !USER_ID_PATTERN.matcher(userId).matches())
            throw new AuthException(HttpStatus.BAD_REQUEST, "ID must be 3-100 characters: letters, numbers, . _ - @");
        if (isBlank(fullName)) throw new AuthException(HttpStatus.BAD_REQUEST, "Full name is required.");
        if (isBlank(email) || !EMAIL_PATTERN.matcher(email).matches())
            throw new AuthException(HttpStatus.BAD_REQUEST, "A valid email is required.");
        if (isBlank(deptCode)) throw new AuthException(HttpStatus.BAD_REQUEST, "Department is required.");

        Organization company = companyForSignUp(body);
        String orgId = company.getId();
        Department department = departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(deptCode, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown department."));

        // Login IDs are unique across all companies, so sign-in does not need to know the company.
        assertLoginIdAvailable(userId, orgId);
        Optional<AuthAccount> existing = accountRepository.findByUserIdAndOrgId(userId, orgId);
        assertSignupEmailFree(email, orgId, userId);
        // Checked last so a mistake elsewhere does not use up the proof.
        if (isBlank(body.get("emailToken"))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Verify your email first.");
        }
        try {
            verifyCode(email.toLowerCase(java.util.Locale.ROOT), signupScope(orgId), body.get("emailToken"));
        } catch (AuthException e) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Your email verification has expired. Verify your email again.");
        }

        AuthAccount account = existing.orElseGet(AuthAccount::new);
        account.setUserId(userId);
        account.setOrgId(orgId);
        account.setFullName(fullName);
        account.setEmail(email);
        account.setPhone(phone);
        account.setPhoneCountryCode("+855");
        account.setDeptCode(department.getDepartmentCode());
        account.setDeptName(department.getName());
        account.setPosition(isBlank(position) ? "Staff" : position);
        account.setEmpNo(empNo);
        account.setPasswordHash(null);
        account.setMustChangePassword(false);
        account.setFailedCount(0);
        account.setLocked(false);
        account.setEnabled(true);
        account.setRequestStatus(AuthAccount.STATUS_PENDING);
        accountRepository.save(account);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        payload.put("eml", maskEmail(email));
        payload.put("isUsed", AuthAccount.STATUS_PENDING);
        payload.put("companyName", company.getName());
        return payload;
    }

    /** Company the employee is joining: by company code (normal case) or legacy organization ID. */
    private Organization companyForSignUp(Map<String, String> body) {
        String code = trim(body.get("companyCode"));
        Organization company;
        if (!isBlank(code)) {
            company = organizationRepository.findByCodeIgnoreCase(code)
                    .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown company code. Ask your HR for it."));
        } else {
            String orgId = org(body.get("use_intt_id") != null ? body.get("use_intt_id") : body.get("useInttId"));
            if (orgId == null) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Enter your company code. Ask your HR for it.");
            }
            company = organizationRepository.findById(orgId)
                    .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown company code. Ask your HR for it."));
        }
        if (!company.isActive()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "This company is not active yet.");
        }
        return company;
    }

    /**
     * Rejects an ID that is already used anywhere (any company), except a removed account of the
     * same company that may be re-registered.
     */
    // ------------------------------------------------------- employee sign-up checks

    private static final String PURPOSE_EMPLOYEE_SIGNUP = "EMPLOYEE_SIGNUP";
    private static final String PURPOSE_EMAIL_PROOF = "EMAIL_VERIFIED";
    private static final int EMAIL_PROOF_MINUTES = 30;

    /** Codes and proofs of an employee sign-up are kept per company and email. */
    private static String signupScope(String orgId) {
        String s = "EMP_SIGNUP:" + orgId;
        return s.length() > 50 ? s.substring(0, 50) : s;
    }

    private static String signupEmail(String email) {
        String e = trim(email);
        if (isBlank(e) || !EMAIL_PATTERN.matcher(e).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "A valid email is required.");
        }
        return e.toLowerCase(java.util.Locale.ROOT);
    }

    /** Sign-up form: is this ID free? Answers instead of throwing, so the form can show it inline. */
    @Transactional(readOnly = true)
    public Map<String, Object> checkSignupId(String userId, String companyCode) {
        String id = trim(nvl(userId, ""));
        Map<String, Object> m = new LinkedHashMap<>();
        if (!USER_ID_PATTERN.matcher(id).matches()) {
            m.put("available", false);
            m.put("message", "Use 3-100 characters: letters, numbers, . _ - @");
            return m;
        }
        String orgId = isBlank(companyCode) ? "" : organizationRepository.findByCodeIgnoreCase(trim(companyCode))
                .map(Organization::getId).orElse("");
        try {
            assertLoginIdAvailable(id, orgId);
            m.put("available", true);
        } catch (AuthException e) {
            m.put("available", false);
            m.put("message", e.getMessage());
        }
        return m;
    }

    /** Sign-up form: email a code to prove the email belongs to the person joining the company. */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> sendSignupEmailCode(String companyCode, String email, String name) {
        Organization company = companyForSignUp(Map.of("companyCode", nvl(trim(companyCode), "")));
        String e = signupEmail(email);
        assertSignupEmailFree(e, company.getId(), null);
        issueCode(e, signupScope(company.getId()), PURPOSE_EMPLOYEE_SIGNUP, e, isBlank(name) ? e : trim(name));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eml", maskEmail(e));
        return m;
    }

    /**
     * Sign-up form: checks the emailed code and returns a proof that is good for
     * {@value #EMAIL_PROOF_MINUTES} minutes; the sign-up request must carry it.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> verifySignupEmail(String companyCode, String email, String code) {
        Organization company = companyForSignUp(Map.of("companyCode", nvl(trim(companyCode), "")));
        String e = signupEmail(email);
        String scope = signupScope(company.getId());
        verifyCode(e, scope, code);

        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String proof = java.util.HexFormat.of().formatHex(bytes);
        otpRepository.save(OtpToken.builder()
                .userId(e)
                .orgId(scope)
                .codeHash(sha256(proof))
                .purpose(PURPOSE_EMAIL_PROOF)
                .expiresAt(LocalDateTime.now().plusMinutes(EMAIL_PROOF_MINUTES))
                .attempts(0)
                .used(false)
                .createdAt(LocalDateTime.now())
                .build());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("emailToken", proof);
        m.put("eml", e);
        return m;
    }

    private void assertSignupEmailFree(String email, String orgId, String userId) {
        boolean taken = accountRepository.findByEmailIgnoreCaseAndOrgId(email, orgId).stream()
                .anyMatch(a -> !AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus()) && (userId == null || !a.getUserId().equals(userId)));
        if (taken) {
            throw new AuthException(HttpStatus.CONFLICT, "This email is already used by an account in this company. Sign in instead, or use another email.");
        }
    }

    public void assertLoginIdAvailable(String userId, String orgId) {
        if (userRepository.existsByLoginIdIgnoreCase(userId)) {
            throw new AuthException(HttpStatus.CONFLICT, "This ID is already taken. Choose another ID, or sign in.");
        }
        for (AuthAccount a : accountRepository.findByUserIdIgnoreCase(userId)) {
            boolean reusable = AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus()) && a.getOrgId().equals(orgId);
            if (reusable) continue;
            throw new AuthException(HttpStatus.CONFLICT, AuthAccount.STATUS_PENDING.equals(a.getRequestStatus()) && a.getOrgId().equals(orgId)
                    ? "A sign-up request for this ID is already waiting for HR approval."
                    : "This ID is already taken. Choose another ID, or sign in.");
        }
    }

    // ------------------------------------------------------------- HR actions

    /** Accounts of the organization: UMS shows the ones with isUsed = N as sign-up requests. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAccounts() {
        requireHrAdmin();
        return accountRepository.findByOrgIdOrderByCreatedAtDesc(hrOrgId()).stream()
                .map(this::toAccountView)
                .toList();
    }

    /** Sidebar badge numbers for HR: sign-up requests waiting and locked accounts. */
    @Transactional(readOnly = true)
    public Map<String, Long> accountCounts() {
        requireHrAdmin();
        String org = hrOrgId();
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("pendingSignups", accountRepository.countByOrgIdAndRequestStatus(org, AuthAccount.STATUS_PENDING));
        m.put("lockedAccounts", accountRepository.countByOrgIdAndLockedTrue(org));
        return m;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> lockedAccounts() {
        requireHrAdmin();
        return accountRepository.findByOrgIdAndLockedTrue(hrOrgId()).stream()
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("userId", a.getUserId());
                    m.put("count", Math.max(a.getFailedCount(), 1));
                    m.put("locked", true);
                    return m;
                })
                .toList();
    }

    /** Public view (masked email) for the sign-in page; full view for HR. */
    @Transactional
    public Map<String, Object> accountDetail(String loginId, String orgId) {
        AuthAccount account = resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "User is not found."));
        if (isHrAdmin() && account.getOrgId().equals(hrOrgId())) {
            return toAccountView(account);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", account.getUserId());
        m.put("eml", maskEmail(account.getEmail()));
        return m;
    }

    /** True when the ID can sign in (the old "is the account synchronized" check). */
    @Transactional
    public boolean isActiveAccount(String loginId, String orgId) {
        return resolve(loginId, orgId)
                .filter(a -> AuthAccount.STATUS_APPROVED.equals(a.getRequestStatus()) && a.isEnabled())
                .isPresent();
    }

    /** HR approves a sign-up request (after the employee record is created). Issues a temporary password. */
    @Transactional
    public Map<String, Object> approve(String userId) {
        requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Sign-up request not found."));
        account.setRequestStatus(AuthAccount.STATUS_APPROVED);
        account.setEnabled(true);
        if (account.getPasswordHash() != null && !account.isMustChangePassword()) {
            accountRepository.save(account);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", account.getUserId());
            m.put("emailSent", false);
            return m;
        }
        return issueTemporaryPassword(account, "Your CO-HR account has been approved");
    }

    /** Fails unless the signed-in HR admin's company has a sign-up request (account) with this ID. */
    @Transactional
    public void requirePendingRequest(String userId) {
        requireHrAdmin();
        accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Sign-up request not found."));
    }

    /** HR sets a new temporary password (also unlocks the account). */
    @Transactional
    public Map<String, Object> adminResetPassword(String userId) {
        requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        assertApprovedAndEnabled(account);
        return issueTemporaryPassword(account, "Your CO-HR password has been reset");
    }

    /**
     * Creates (or re-enables) the login account of an employee HR added directly, and emails a
     * temporary password. Returns {userId, emailSent, temporaryPassword}.
     */
    @Transactional
    public Map<String, Object> createLoginForEmployee(User user) {
        String orgId = user.getOrganization().getId();
        AuthAccount account = accountRepository.findByUserIdAndOrgId(user.getLoginId(), orgId).orElseGet(AuthAccount::new);
        account.setUserId(user.getLoginId());
        account.setOrgId(orgId);
        copyProfile(user, account);
        account.setEnabled(true);
        account.setRequestStatus(AuthAccount.STATUS_APPROVED);
        return issueTemporaryPassword(account, "Your CO-HR account is ready");
    }

    /** Keeps the login account in step with the employee record (name, email, department ...). */
    @Transactional
    public void syncAccountProfile(User user, String previousUserId) {
        if (user.getOrganization() == null) return;
        accountRepository.findByUserIdAndOrgId(nvl(previousUserId, user.getLoginId()), user.getOrganization().getId())
                .ifPresent(account -> {
                    account.setUserId(user.getLoginId());
                    copyProfile(user, account);
                    boolean active = "Y".equalsIgnoreCase(user.getActiveStatus());
                    if (!AuthAccount.STATUS_PENDING.equals(account.getRequestStatus())) {
                        account.setEnabled(active);
                    }
                    accountRepository.save(account);
                });
    }

    /** Login status shown in employee lists: NO_LOGIN, PENDING, ACTIVE, MUST_CHANGE_PASSWORD, LOCKED, DISABLED. */
    @Transactional(readOnly = true)
    public Map<String, String> loginStatuses(String orgId) {
        Map<String, String> m = new HashMap<>();
        for (AuthAccount a : accountRepository.findByOrgId(orgId)) {
            String st;
            if (AuthAccount.STATUS_PENDING.equals(a.getRequestStatus())) st = "PENDING";
            else if (AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus()) || !a.isEnabled()) st = "DISABLED";
            else if (a.isLocked()) st = "LOCKED";
            else if (a.getPasswordHash() == null) st = "NO_PASSWORD";
            else if (a.isMustChangePassword()) st = "MUST_CHANGE_PASSWORD";
            else st = "ACTIVE";
            m.put(a.getUserId().toLowerCase(), st);
        }
        return m;
    }

    private static void copyProfile(User user, AuthAccount account) {
        account.setFullName(nvl(user.getFullName(), user.getName()));
        account.setEmail(user.getEmail());
        account.setPhone(user.getPhone());
        account.setPosition(user.getPosition());
        account.setEmpNo(user.getInternalId());
        if (user.getDepartment() != null) {
            account.setDeptCode(user.getDepartment().getDepartmentCode());
            account.setDeptName(user.getDepartment().getName());
        }
    }

    /** Platform admin: emails a temporary password to any company's user (e.g. a locked-out HR admin). */
    @Transactional
    public Map<String, Object> platformResetPassword(String orgId, String userId) {
        if (!isPlatformAdmin()) throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        AuthAccount account = accountRepository.findByUserIdAndOrgId(trim(nvl(userId, "")), trim(nvl(orgId, "")))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        assertApprovedAndEnabled(account);
        return issueTemporaryPassword(account, "Your CO-HR password has been reset");
    }

    /** The signed-in user's login account, if any. */
    public Optional<AuthAccount> currentAccount() {
        return currentPrincipal()
                .flatMap(p -> accountRepository.findByUserIdAndOrgId(p.getUserId(), org(p.getUSE_INTT_ID())));
    }

    private Map<String, Object> issueTemporaryPassword(AuthAccount account, String subject) {
        String temp = generateTemporaryPassword();
        account.setPasswordHash(passwordEncoder.encode(temp));
        account.setMustChangePassword(true);
        account.setFailedCount(0);
        account.setLocked(false);
        account.setPasswordChangeAllowedUntil(null);
        accountRepository.save(account);
        otpRepository.invalidateAll(account.getUserId(), account.getOrgId());

        // Sent in the background after the change commits: the mail server can take ~15 s to answer.
        // emailSent means the email was queued; a delivery failure is logged by EmailService.
        boolean emailSent = !isBlank(account.getEmail());
        if (emailSent) {
            emailService.sendEmailAfterCommit(account.getEmail(), subject,
                    "Hello " + nvl(account.getFullName(), account.getUserId()) + ",\n\n"
                            + "ID: " + account.getUserId() + "\n"
                            + "Temporary password: " + temp + "\n\n"
                            + "You will be asked to choose a new password when you sign in.\n");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", account.getUserId());
        m.put("emailSent", emailSent);
        m.put("temporaryPassword", temp);
        return m;
    }

    /** HR rejects a pending request, or removes an approved account's access. Idempotent. */
    @Transactional
    public void removeRequest(String userId) {
        requireHrAdmin();
        accountRepository.findByUserIdAndOrgId(userId, hrOrgId()).ifPresent(a -> {
            if (AuthAccount.STATUS_PENDING.equals(a.getRequestStatus())) {
                accountRepository.delete(a);
            } else {
                a.setRequestStatus(AuthAccount.STATUS_REMOVED);
                a.setEnabled(false);
                accountRepository.save(a);
            }
        });
    }

    /** Disables sign-in and clears the password. Idempotent. */
    @Transactional
    public void removeAuth(String userId) {
        requireHrAdmin();
        disableAccount(userId, hrOrgId());
    }

    /** Employee deletes their own login after confirming an emailed code. */
    @Transactional(noRollbackFor = AuthException.class)
    public void deleteOwnAuth(String userId, String orgId, String code) {
        Auth principal = currentPrincipal()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        if (!principal.getUserId().equals(userId) && !isHrAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "You can only delete your own account.");
        }
        confirmOtp(userId, orgId, code);
        disableAccount(userId, principal.getUSE_INTT_ID());
    }

    private void disableAccount(String userId, String orgId) {
        accountRepository.findByUserIdAndOrgId(userId, org(orgId)).ifPresent(a -> {
            a.setEnabled(false);
            a.setRequestStatus(AuthAccount.STATUS_REMOVED);
            a.setPasswordHash(null);
            a.setMustChangePassword(false);
            accountRepository.save(a);
            otpRepository.invalidateAll(a.getUserId(), a.getOrgId());
        });
    }

    @Transactional
    public void resetLock(String userId) {
        requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        account.setLocked(false);
        account.setFailedCount(0);
        accountRepository.save(account);
    }

    /**
     * Departments for the public sign-up form. Only by company code: raw company IDs are not
     * accepted, so nobody can list another company's departments by guessing its ID.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> departmentsByCompanyCode(String companyCode) {
        if (isBlank(companyCode)) return List.of();
        return organizationRepository.findByCodeIgnoreCase(companyCode.trim())
                .filter(Organization::isActive)
                .map(company -> departments(company.getId()))
                .orElse(List.of());
    }

    /** Departments of one company (internal; the public form goes through the company code). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> departments(String orgId) {
        if (org(orgId) == null) return List.of();
        return departmentRepository.findByOrganizationId(org(orgId)).stream()
                .filter(d -> !isBlank(d.getDepartmentCode()))
                .sorted(Comparator.comparing(d -> nvl(d.getName(), "")))
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", d.getDepartmentCode());
                    m.put("name", d.getName());
                    return m;
                })
                .toList();
    }

    /** Company name and departments for the employee sign-up form, looked up by company code (public). */
    @Transactional(readOnly = true)
    public Map<String, Object> companyByCode(String code) {
        Organization company = organizationRepository.findByCodeIgnoreCase(trim(nvl(code, "")))
                .filter(Organization::isActive)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Unknown company code. Ask your HR for it."));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", company.getCode());
        m.put("name", company.getName());
        m.put("logo", company.getLogo());
        m.put("brandColor", company.getBrandColor());
        m.put("departments", departments(company.getId()));
        return m;
    }

    /** Creates accounts (no password, approved) for every employee of every company that has none yet (startup). */
    @Transactional
    public int provisionMissingAccounts() {
        return provisionMissing(userRepository.findAll());
    }

    /** Same, limited to the signed-in HR admin's company (UMS "Update" button). */
    @Transactional
    public int provisionMissingAccountsForMyCompany() {
        requireHrAdmin();
        return provisionMissing(userRepository.findByOrganization_Id(hrOrgId()));
    }

    private int provisionMissing(List<User> users) {
        int created = 0;
        for (User user : users) {
            if (isBlank(user.getLoginId()) || user.getOrganization() == null) continue;
            if (accountRepository.findByUserIdAndOrgId(user.getLoginId(), user.getOrganization().getId()).isEmpty()) {
                provisionFromUser(user);
                created++;
            }
        }
        return created;
    }

    // ------------------------------------------------------- session & tokens

    /** Session for the current request's token (GET /v1/session). */
    @Transactional
    public Map<String, Object> currentSession(String token) {
        Auth principal = currentPrincipal()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Session expired. Please sign in again."));
        AuthAccount account = accountRepository.findByUserIdAndOrgId(principal.getUserId(), principal.getUSE_INTT_ID())
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Session expired. Please sign in again."));
        User user = requireActiveEmployee(account);
        Map<String, Object> session = sessionFields(account, user);
        session.put("token", token);
        return session;
    }

    /**
     * Principal for the JWT filter. Returns empty when the account is missing, disabled or not approved,
     * which makes the request unauthenticated.
     */
    @Transactional(readOnly = true)
    public Optional<Auth> loadPrincipal(String userId, String orgId) {
        if (isBlank(userId)) return Optional.empty();
        String o = org(orgId);
        if (o == null) return Optional.empty(); // every session belongs to a company
        if (organizationRepository.findById(o).map(org -> !org.isActive()).orElse(false)) return Optional.empty();
        Optional<User> user = userRepository.findByLoginIdAndOrganization_Id(userId, o);
        Optional<AuthAccount> account = accountRepository.findByUserIdAndOrgId(userId, o);
        if (account.isPresent()) {
            AuthAccount a = account.get();
            if (!a.isEnabled() || !AuthAccount.STATUS_APPROVED.equals(a.getRequestStatus())) return Optional.empty();
        } else if (user.isEmpty()) {
            return Optional.empty();
        }
        Auth auth = new Auth();
        auth.setUserId(userId);
        auth.setUSE_INTT_ID(o);
        auth.setEnabled(true);
        user.ifPresent(u -> {
            auth.setFLNM(u.getFullName());
            auth.setEML(u.getEmail());
            auth.setCLPH_NO(u.getPhone());
            auth.setJBCL_NM(u.getPosition());
            auth.setPRFL_PHTG(u.getProfilePhoto());
            if (u.getDepartment() != null) {
                auth.setDVSN_CD(u.getDepartment().getDepartmentCode());
                auth.setDVSN_NM(u.getDepartment().getName());
            }
        });
        if (user.isEmpty()) {
            account.ifPresent(a -> {
                auth.setFLNM(a.getFullName());
                auth.setEML(a.getEmail());
                auth.setDVSN_CD(a.getDeptCode());
                auth.setDVSN_NM(a.getDeptName());
                auth.setJBCL_NM(a.getPosition());
            });
        }
        return Optional.of(auth);
    }

    private Map<String, Object> buildSession(AuthAccount account, User user) {
        Map<String, Object> session = sessionFields(account, user);
        session.put("token", jwtTokenUtils.generateToken(account.getUserId(), account.getOrgId()));
        return session;
    }

    /** Session payload; field names are the ones the frontend reads. */
    private Map<String, Object> sessionFields(AuthAccount account, User user) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("userId", account.getUserId());
        s.put("use_intt_id", account.getOrgId());
        s.put("useInttId", account.getOrgId());
        s.put("flnm", nvl(user.getFullName(), account.getFullName()));
        s.put("eml", nvl(user.getEmail(), account.getEmail()));
        s.put("clph_NO", nvl(user.getPhone(), account.getPhone()));
        s.put("clph_NTNL_CD", nvl(account.getPhoneCountryCode(), "+855"));
        s.put("jbcl_NM", nvl(user.getPosition(), account.getPosition()));
        s.put("prfl_PHTG", nvl(user.getProfilePhoto(), account.getProfilePhoto()));
        s.put("emp_NO", nvl(user.getInternalId(), account.getEmpNo()));
        if (user.getDepartment() != null) {
            s.put("dvsn_CD", user.getDepartment().getDepartmentCode());
            s.put("dvsn_NM", user.getDepartment().getName());
        } else {
            s.put("dvsn_CD", account.getDeptCode());
            s.put("dvsn_NM", account.getDeptName());
        }
        s.put("mustChangePassword", false);
        s.put("platformAdmin", account.isPlatformAdmin());
        if (user != null) {
            var role = roleService.getObject().roleOf(user);
            if (role != null) {
                s.put("roleName", role.getName());
                s.put("permissions", new java.util.ArrayList<>(role.getPermissions()));
            }
        }
        organizationRepository.findById(account.getOrgId()).ifPresent(o -> {
            s.put("companyName", o.getName());
            s.put("companyCode", o.getCode());
        });
        return s;
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Finds the account by login ID or email in any company (login IDs are unique across companies;
     * {@code orgHint} only breaks ties for old duplicate data). Creates an account on the fly for
     * existing employees that have none yet.
     */
    private Optional<AuthAccount> resolve(String loginId, String orgHint) {
        if (isBlank(loginId)) return Optional.empty();
        String id = loginId.trim();

        Optional<AuthAccount> byId = pickOne(accountRepository.findByUserIdIgnoreCase(id), orgHint,
                "Several accounts use this ID. Contact HR.");
        if (byId.isPresent()) return byId;

        if (id.contains("@")) {
            List<AuthAccount> byEmail = accountRepository.findByEmailIgnoreCase(id).stream()
                    .filter(a -> !AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus()))
                    .toList();
            Optional<AuthAccount> one = pickOne(byEmail, orgHint, "Several accounts use this email. Sign in with your ID instead.");
            if (one.isPresent()) return one;
        }

        List<User> users = userRepository.findAll().stream()
                .filter(u -> !isBlank(u.getLoginId()))
                .filter(u -> id.equalsIgnoreCase(u.getLoginId())
                        || (id.contains("@") && id.equalsIgnoreCase(u.getEmail()) && "Y".equalsIgnoreCase(u.getActiveStatus())))
                .toList();
        if (users.size() > 1) {
            throw new AuthException(HttpStatus.CONFLICT, "Several accounts match. Sign in with your ID instead.");
        }
        if (users.isEmpty()) return Optional.empty();
        User user = users.get(0);
        if (user.getOrganization() == null) return Optional.empty();
        String userOrg = user.getOrganization().getId();
        Optional<AuthAccount> existing = accountRepository.findByUserIdAndOrgId(user.getLoginId(), userOrg);
        return existing.isPresent() ? existing : Optional.of(provisionFromUser(user));
    }

    private Optional<AuthAccount> pickOne(List<AuthAccount> matches, String orgHint, String conflictMessage) {
        if (matches.isEmpty()) return Optional.empty();
        if (matches.size() == 1) return Optional.of(matches.get(0));
        List<AuthAccount> live = matches.stream().filter(a -> !AuthAccount.STATUS_REMOVED.equals(a.getRequestStatus())).toList();
        if (live.size() == 1) return Optional.of(live.get(0));
        if (!isBlank(orgHint)) {
            List<AuthAccount> inOrg = live.stream().filter(a -> a.getOrgId().equals(orgHint.trim())).toList();
            if (inOrg.size() == 1) return Optional.of(inOrg.get(0));
        }
        throw new AuthException(HttpStatus.CONFLICT, conflictMessage);
    }

    /** Account with this login ID in the signed-in HR admin's company. */
    private Optional<AuthAccount> accountInHrCompany(String userId) {
        String hrOrg = hrOrgId();
        return accountRepository.findByUserIdIgnoreCase(trim(nvl(userId, ""))).stream()
                .filter(a -> a.getOrgId().equals(hrOrg))
                .findFirst()
                .or(() -> resolve(userId, hrOrg).filter(a -> a.getOrgId().equals(hrOrg)));
    }

    /** Company of the signed-in user (HR actions are always limited to it). */
    public String hrOrgId() {
        return currentPrincipal().map(Auth::getUSE_INTT_ID).map(LocalAuthService::org)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
    }

    /** True when the signed-in user is a platform super-admin. */
    public boolean isPlatformAdmin() {
        return currentPrincipal()
                .flatMap(p -> accountRepository.findByUserIdAndOrgId(p.getUserId(), org(p.getUSE_INTT_ID())))
                .map(AuthAccount::isPlatformAdmin)
                .orElse(false);
    }

    private AuthAccount provisionFromUser(User user) {
        AuthAccount a = new AuthAccount();
        a.setUserId(user.getLoginId());
        a.setOrgId(user.getOrganization().getId());
        a.setFullName(user.getFullName());
        a.setEmail(user.getEmail());
        a.setPhone(user.getPhone());
        a.setPhoneCountryCode("+855");
        a.setPosition(user.getPosition());
        a.setEmpNo(user.getInternalId());
        a.setProfilePhoto(user.getProfilePhoto());
        if (user.getDepartment() != null) {
            a.setDeptCode(user.getDepartment().getDepartmentCode());
            a.setDeptName(user.getDepartment().getName());
        }
        a.setEnabled(!"N".equalsIgnoreCase(user.getActiveStatus()));
        a.setRequestStatus(AuthAccount.STATUS_APPROVED);
        return accountRepository.save(a);
    }

    private void assertApprovedAndEnabled(AuthAccount account) {
        if (AuthAccount.STATUS_PENDING.equals(account.getRequestStatus())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Your sign-up request is waiting for HR approval.");
        }
        if (!account.isEnabled() || AuthAccount.STATUS_REMOVED.equals(account.getRequestStatus())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "This account has been disabled. Contact HR.");
        }
        organizationRepository.findById(account.getOrgId()).ifPresent(company -> {
            if (Organization.STATUS_PENDING.equals(company.getStatus())) {
                throw new AuthException(HttpStatus.FORBIDDEN, "Your company registration is waiting for approval. We will email you once it is approved.");
            }
            if (Organization.STATUS_SUSPENDED.equals(company.getStatus())) {
                throw new AuthException(HttpStatus.FORBIDDEN, "CO-HR access for your company is suspended. Contact support.");
            }
            if (Organization.STATUS_REJECTED.equals(company.getStatus())) {
                throw new AuthException(HttpStatus.FORBIDDEN, "Your company registration was not approved. Contact support.");
            }
        });
    }

    private void assertCanSignIn(AuthAccount account) {
        assertApprovedAndEnabled(account);
        if (account.isLocked()) {
            throw new AuthException(HttpStatus.LOCKED,
                    "Your account is locked after " + maxFailedAttempts + " failed attempts. Reset your password by email or ask HR to unlock it.");
        }
    }

    private User requireActiveEmployee(AuthAccount account) {
        User user = userRepository.findByLoginIdAndOrganization_Id(account.getUserId(), account.getOrgId())
                .orElseThrow(() -> new AuthException(HttpStatus.FORBIDDEN, "Your employee record has not been created yet. Contact HR."));
        if ("N".equalsIgnoreCase(user.getActiveStatus())) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Your employee record is inactive. Contact HR.");
        }
        return user;
    }

    public Optional<Auth> currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Auth auth) {
            return Optional.of(auth);
        }
        return Optional.empty();
    }

    private boolean isHrAdmin() {
        return currentPrincipal()
                .flatMap(p -> userRepository.findByLoginIdAndOrganization_Id(p.getUserId(), org(p.getUSE_INTT_ID())))
                .map(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                .orElse(false);
    }

    private void requireHrAdmin() {
        if (currentPrincipal().isEmpty()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        }
        if (!isHrAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can do this.");
        }
    }

    private Map<String, Object> toAccountView(AuthAccount a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getUserId());
        m.put("userId", a.getUserId());
        m.put("use_INTT_ID", a.getOrgId());
        m.put("companyName", organizationRepository.findById(a.getOrgId()).map(Organization::getName).orElse(null));
        m.put("flnm", a.getFullName());
        m.put("eml", a.getEmail());
        m.put("clph_NO", a.getPhone());
        m.put("clph_NTNL_CD", a.getPhoneCountryCode());
        m.put("dvsn_CD", a.getDeptCode());
        m.put("dvsn_NM", a.getDeptName());
        m.put("jbcl_NM", a.getPosition());
        m.put("emp_NO", a.getEmpNo());
        m.put("prfl_PHTG", a.getProfilePhoto());
        m.put("isUsed", a.getRequestStatus());
        m.put("enabled", a.isEnabled());
        m.put("locked", a.isLocked());
        m.put("hasPassword", a.getPasswordHash() != null);
        m.put("mustChangePassword", a.isMustChangePassword());
        m.put("createdAt", a.getCreatedAt());
        m.put("lastLoginAt", a.getLastLoginAt());
        return m;
    }

    String generateTemporaryPassword() {
        String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        String lower = "abcdefghijkmnpqrstuvwxyz";
        String digits = "23456789";
        String all = upper + lower + digits + SPECIALS;
        List<Character> chars = new ArrayList<>();
        chars.add(upper.charAt(random.nextInt(upper.length())));
        chars.add(lower.charAt(random.nextInt(lower.length())));
        chars.add(digits.charAt(random.nextInt(digits.length())));
        chars.add(SPECIALS.charAt(random.nextInt(SPECIALS.length())));
        for (int i = 0; i < 6; i++) chars.add(all.charAt(random.nextInt(all.length())));
        Collections.shuffle(chars, random);
        StringBuilder sb = new StringBuilder();
        chars.forEach(sb::append);
        return sb.toString();
    }

    /** Removes expired codes once a day. */
    @Scheduled(cron = "0 30 3 * * ?")
    @Transactional
    public void purgeExpiredOtps() {
        int removed = otpRepository.deleteExpiredBefore(LocalDateTime.now().minusDays(1));
        if (removed > 0) log.info("Purged {} expired OTP codes", removed);
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return email;
        int at = email.indexOf('@');
        String local = email.substring(0, at);
        int keep = Math.min(2, local.length());
        return local.substring(0, keep) + "*".repeat(Math.max(local.length() - keep, 3)) + email.substring(at);
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Trimmed company ID, or null when none was given (there is no default company). */
    private static String org(String orgId) {
        return isBlank(orgId) ? null : orgId.trim();
    }

    public static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static String trim(String s) {
        return s == null ? null : s.trim();
    }

    public static String nvl(String a, String b) {
        return isBlank(a) ? b : a;
    }
}
