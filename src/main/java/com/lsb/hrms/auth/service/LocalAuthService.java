package com.lsb.hrms.auth.service;

import com.lsb.hrms.common.security.JwtTokenUtils;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.auth.model.Auth;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.model.OtpToken;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.auth.repository.OtpTokenRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.auth.service.EmailService;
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
    private final AuthCodes authCodes;
    private final AuthCurrentUser authCurrentUser;

    private static final Logger log = LoggerFactory.getLogger(LocalAuthService.class);

    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String SPECIALS = "!@#$%^&*";

    public static final String PURPOSE_LOGIN = "LOGIN";
    public static final String PURPOSE_RESET = "RESET_PASSWORD";

    private final AuthAccountRepository accountRepository;
    private final OtpTokenRepository otpRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.lsb.hrms.employee.service.RoleService> roleService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtTokenUtils jwtTokenUtils;
    private final GoogleIdTokenService googleIdTokenService;

    @Value("${app.auth.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${app.auth.otp-ttl-minutes:5}")
    private int otpTtlMinutes;

    @Value("${app.auth.password-change-window-minutes:15}")
    private int passwordChangeWindowMinutes;

    // ------------------------------------------------------------------ login

    /** Password login. The ID may be the login ID or the employee's email. */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> loginWithPassword(String loginId, String password, String orgId) {
        if (AuthText.isBlank(loginId) || AuthText.isBlank(password)) {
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

        if (account.isPlatformAdmin()) return startSecondStep(account);

        account.setLastLoginAt(LocalDateTime.now());
        accountRepository.save(account);
        return buildSession(account, user);
    }

    /**
     * Platform admins can manage every company, so a password alone does not sign them in: it emails a
     * code, and only that code (within a few minutes) finishes the sign-in. No session is issued here.
     */
    private Map<String, Object> startSecondStep(AuthAccount account) {
        if (AuthText.isBlank(account.getEmail())) {
            throw new AuthException(HttpStatus.FORBIDDEN,
                    "Platform admins need an email address for the sign-in code. Ask another platform admin to add one.");
        }
        account.setSecondStepUntil(LocalDateTime.now().plusMinutes(otpTtlMinutes));
        accountRepository.save(account);
        authCodes.issueCode(account.getUserId(), account.getOrgId(), PURPOSE_LOGIN, account.getEmail(),
                AuthText.nvl(account.getFullName(), account.getUserId()));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("secondStepRequired", true);
        payload.put("userId", account.getUserId());
        payload.put("use_intt_id", account.getOrgId());
        // the password was right, so showing where the code went tells a stranger nothing new
        payload.put("eml", AuthText.maskEmail(account.getEmail()));
        payload.put("expiresInSeconds", otpTtlMinutes * 60);
        return payload;
    }

    /** True while a platform admin may finish signing in with the emailed code (password already checked). */
    private static boolean inSecondStep(AuthAccount account) {
        return account.getSecondStepUntil() != null && account.getSecondStepUntil().isAfter(LocalDateTime.now());
    }

    /** The account's own signed-in user (e.g. the header's password change), not a fresh sign-in. */
    private boolean isSelf(AuthAccount account) {
        return authCurrentUser.currentPrincipal()
                .map(p -> account.getUserId().equals(p.getUserId()) && account.getOrgId().equals(p.getUSE_INTT_ID()))
                .orElse(false);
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
        boolean hinted = !AuthText.isBlank(orgHint) && matches.stream().anyMatch(a -> a.getOrgId().equals(orgHint.trim()));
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
        if (account.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Platform admins sign in with their ID and password, then the emailed code.");
        }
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
        // An unknown ID gets the same calm answer as a real one, so nobody can test which IDs exist.
        AuthAccount account = resolve(loginId, orgId).orElse(null);
        if (account == null) return noCodeSent(loginId);
        if (PURPOSE_RESET.equals(purpose)) {
            // forgot password: the same answer for a closed account or one without an email
            try {
                assertApprovedAndEnabled(account); // a locked account may still reset its password by email
            } catch (AuthException e) {
                return noCodeSent(loginId);
            }
            if (AuthText.isBlank(account.getEmail())) return noCodeSent(loginId);
        } else {
            assertCanSignIn(account);
            // A platform admin gets a sign-in code only after their password (or while signed in):
            // the same calm reply as for any ID, without sending anything.
            if (PURPOSE_LOGIN.equals(purpose) && account.isPlatformAdmin() && !inSecondStep(account) && !isSelf(account)) {
                return noCodeSent(loginId);
            }
        }
        if (AuthText.isBlank(account.getEmail())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "No email address is registered for this account. Contact HR.");
        }

        authCodes.issueCode(account.getUserId(), account.getOrgId(), purpose, account.getEmail(),
                AuthText.nvl(account.getFullName(), account.getUserId()));

        Map<String, Object> payload = noCodeSent(loginId);
        // The masked email and company only go back to the account's own signed-in user, so a signed-out
        // caller gets the same reply for a real ID as for an unknown one.
        if (isSelf(account)) {
            payload.put("use_intt_id", account.getOrgId());
            payload.put("eml", AuthText.maskEmail(account.getEmail()));
        }
        return payload;
    }

    /** The reply when no code was sent: looks like a sent one, without the masked email or company. */
    private Map<String, Object> noCodeSent(String loginId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", loginId == null ? "" : loginId.trim());
        payload.put("expiresInSeconds", otpTtlMinutes * 60);
        return payload;
    }

    /** A code for an ID that does not exist is simply wrong, like any other wrong code. */
    private AuthException wrongCode() {
        return new AuthException(HttpStatus.BAD_REQUEST, "The verification code is incorrect.");
    }

    /** Login with an emailed code (the "Login ID / OTP" tab and the header password-change flow). */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> loginWithOtp(String loginId, String orgId, String code) {
        AuthAccount account = resolve(loginId, orgId).orElseThrow(this::wrongCode);
        assertCanSignIn(account);
        if (account.isPlatformAdmin() && !inSecondStep(account) && !isSelf(account)) {
            // an emailed code alone is not enough for a platform admin: the password comes first
            throw new AuthException(HttpStatus.FORBIDDEN, "Platform admins sign in with their ID and password first, then the emailed code.");
        }
        consumeOtp(account, code);
        User user = requireActiveEmployee(account);
        account.setSecondStepUntil(null);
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
        AuthAccount account = resolve(loginId, orgId).orElseThrow(this::wrongCode);
        assertApprovedAndEnabled(account);
        consumeOtp(account, code);
    }

    private void consumeOtp(AuthAccount account, String code) {
        authCodes.verifyCode(account.getUserId(), account.getOrgId(), code);
        account.setPasswordChangeAllowedUntil(LocalDateTime.now().plusMinutes(passwordChangeWindowMinutes));
        accountRepository.save(account);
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
        Auth principal = authCurrentUser.currentPrincipal()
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

    /**
     * Rejects an ID that is already used anywhere (any company), except a removed account of the
     * same company that may be re-registered.
     */
    // ------------------------------------------------------- employee sign-up checks

    private static final String PURPOSE_EMPLOYEE_SIGNUP = "EMPLOYEE_SIGNUP";
    private static final String PURPOSE_EMAIL_PROOF = "EMAIL_VERIFIED";
    private static final int EMAIL_PROOF_MINUTES = 30;

    // ------------------------------------------------------------- HR actions

    // ------------------------------------------------------- session & tokens

    /** Session for the current request's token (GET /v1/session). */
    @Transactional
    public Map<String, Object> currentSession(String token) {
        Auth principal = authCurrentUser.currentPrincipal()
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
        if (AuthText.isBlank(userId)) return Optional.empty();
        String o = AuthText.org(orgId);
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
        s.put("flnm", AuthText.nvl(user.getFullName(), account.getFullName()));
        s.put("eml", AuthText.nvl(user.getEmail(), account.getEmail()));
        s.put("clph_NO", AuthText.nvl(user.getPhone(), account.getPhone()));
        s.put("clph_NTNL_CD", AuthText.nvl(account.getPhoneCountryCode(), "+855"));
        s.put("jbcl_NM", AuthText.nvl(user.getPosition(), account.getPosition()));
        s.put("prfl_PHTG", AuthText.nvl(user.getProfilePhoto(), account.getProfilePhoto()));
        s.put("emp_NO", AuthText.nvl(user.getInternalId(), account.getEmpNo()));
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
    Optional<AuthAccount> resolve(String loginId, String orgHint) {
        if (AuthText.isBlank(loginId)) return Optional.empty();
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
                .filter(u -> !AuthText.isBlank(u.getLoginId()))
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
        if (!AuthText.isBlank(orgHint)) {
            List<AuthAccount> inOrg = live.stream().filter(a -> a.getOrgId().equals(orgHint.trim())).toList();
            if (inOrg.size() == 1) return Optional.of(inOrg.get(0));
        }
        throw new AuthException(HttpStatus.CONFLICT, conflictMessage);
    }

    AuthAccount provisionFromUser(User user) {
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

    void assertApprovedAndEnabled(AuthAccount account) {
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
                throw new AuthException(HttpStatus.FORBIDDEN, "E-HRMS access for your company is suspended. Contact support.");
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
}
