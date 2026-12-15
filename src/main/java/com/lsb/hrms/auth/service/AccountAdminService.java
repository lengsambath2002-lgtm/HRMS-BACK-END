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
import com.lsb.hrms.platform.model.PlatformActivity;
import com.lsb.hrms.platform.service.PlatformActivityService;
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

/** HR and platform admins managing sign-in accounts: approve, reset, unlock, remove and create logins. */
@Service
@RequiredArgsConstructor
public class AccountAdminService {

    private static final String SPECIALS = "!@#$%^&*";
    private final AuthAccountRepository accountRepository;
    private final OtpTokenRepository otpRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();
    private final AuthCurrentUser authCurrentUser;
    private final LocalAuthService localAuthService;
    private final PlatformActivityService platformActivity;

    /** Accounts of the organization: UMS shows the ones with isUsed = N as sign-up requests. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAccounts() {
        authCurrentUser.requireHrAdmin();
        return accountRepository.findByOrgIdOrderByCreatedAtDesc(authCurrentUser.hrOrgId()).stream()
                .map(this::toAccountView)
                .toList();
    }

    /** Fails (401/403) unless the signed-in user is an HR admin; batch endpoints check this once up front. */
    public void assertHrAdmin() {
        authCurrentUser.requireHrAdmin();
    }

    /** Sidebar badge numbers for HR: sign-up requests waiting and locked accounts. */
    @Transactional(readOnly = true)
    public Map<String, Long> accountCounts() {
        authCurrentUser.requireHrAdmin();
        String org = authCurrentUser.hrOrgId();
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("pendingSignups", accountRepository.countByOrgIdAndRequestStatus(org, AuthAccount.STATUS_PENDING));
        m.put("lockedAccounts", accountRepository.countByOrgIdAndLockedTrue(org));
        return m;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> lockedAccounts() {
        authCurrentUser.requireHrAdmin();
        return accountRepository.findByOrgIdAndLockedTrue(authCurrentUser.hrOrgId()).stream()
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
        AuthAccount account = localAuthService.resolve(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "User is not found."));
        if (authCurrentUser.isHrAdmin() && account.getOrgId().equals(authCurrentUser.hrOrgId())) {
            return toAccountView(account);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", account.getUserId());
        m.put("eml", AuthText.maskEmail(account.getEmail()));
        return m;
    }

    /** True when the ID can sign in (the old "is the account synchronized" check). */
    @Transactional
    /**
     * Signed in only: whether an ID can sign in. Answers for your own account, or for HR about their own
     * company; anything else is false, so the endpoint cannot be used to find out which IDs exist.
     */
    public boolean isActiveAccount(String loginId, String orgId) {
        var me = authCurrentUser.currentPrincipal()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        String myOrg = AuthText.org(me.getUSE_INTT_ID());
        return localAuthService.resolve(loginId, myOrg)
                .filter(a -> a.getOrgId().equals(myOrg))
                .filter(a -> a.getUserId().equalsIgnoreCase(me.getUserId()) || authCurrentUser.isHrAdmin())
                .filter(a -> AuthAccount.STATUS_APPROVED.equals(a.getRequestStatus()) && a.isEnabled())
                .isPresent();
    }

    /** HR approves a sign-up request (after the employee record is created). Issues a temporary password. */
    @Transactional
    public Map<String, Object> approve(String userId) {
        authCurrentUser.requireHrAdmin();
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
        return issueTemporaryPassword(account, "Your E-HRMS account has been approved");
    }

    /**
     * Fails unless the signed-in HR admin's company has a sign-up request with this ID that is still
     * pending: 404 when there is none, 409 when it was already approved or removed (so approving twice,
     * or "approving" an existing or removed account, creates no employee record).
     */
    @Transactional
    public void requirePendingRequest(String userId) {
        authCurrentUser.requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Sign-up request not found."));
        if (!AuthAccount.STATUS_PENDING.equals(account.getRequestStatus())) {
            throw new AuthException(HttpStatus.CONFLICT, "This sign-up request is no longer pending.");
        }
    }

    /** HR sets a new temporary password (also unlocks the account). */
    @Transactional
    public Map<String, Object> adminResetPassword(String userId) {
        authCurrentUser.requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        localAuthService.assertApprovedAndEnabled(account);
        return issueTemporaryPassword(account, "Your E-HRMS password has been reset");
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
        return issueTemporaryPassword(account, "Your E-HRMS account is ready");
    }

    /** Keeps the login account in step with the employee record (name, email, department ...). */
    @Transactional
    public void syncAccountProfile(User user, String previousUserId) {
        if (user.getOrganization() == null) return;
        accountRepository.findByUserIdAndOrgId(AuthText.nvl(previousUserId, user.getLoginId()), user.getOrganization().getId())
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
        account.setFullName(AuthText.nvl(user.getFullName(), user.getName()));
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
    public Map<String, Object> platformResetPassword(String orgId, String userId, String reason) {
        if (!authCurrentUser.isPlatformAdmin()) throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        AuthAccount account = accountRepository.findByUserIdAndOrgId(AuthText.trim(AuthText.nvl(userId, "")), AuthText.trim(AuthText.nvl(orgId, "")))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        localAuthService.assertApprovedAndEnabled(account);
        if (AuthText.isBlank(reason)) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Give a reason. It is kept in the record.");
        }
        // Only the user may see the new password: it goes to their email, never to the platform admin.
        if (AuthText.isBlank(account.getEmail())) {
            throw new AuthException(HttpStatus.BAD_REQUEST,
                    "This user has no email address, so a temporary password cannot be sent. Ask the company to add one.");
        }
        Map<String, Object> m = issueTemporaryPassword(account, "Your E-HRMS password has been reset");
        m.remove("temporaryPassword");
        platformActivity.record(account.getOrgId(), PlatformActivity.RESET_PASSWORD, account.getUserId(), reason, null);
        return m;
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
        boolean emailSent = !AuthText.isBlank(account.getEmail());
        if (emailSent) {
            emailService.sendEmailAfterCommit(account.getEmail(), subject,
                    "Hello " + AuthText.nvl(account.getFullName(), account.getUserId()) + ",\n\n"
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
        authCurrentUser.requireHrAdmin();
        accountRepository.findByUserIdAndOrgId(userId, authCurrentUser.hrOrgId()).ifPresent(a -> {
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
        authCurrentUser.requireHrAdmin();
        disableAccount(userId, authCurrentUser.hrOrgId());
    }

    /** Employee deletes their own login after confirming an emailed code. */
    @Transactional(noRollbackFor = AuthException.class)
    public void deleteOwnAuth(String userId, String orgId, String code) {
        Auth principal = authCurrentUser.currentPrincipal()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        if (!principal.getUserId().equals(userId) && !authCurrentUser.isHrAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "You can only delete your own account.");
        }
        localAuthService.confirmOtp(userId, orgId, code);
        disableAccount(userId, principal.getUSE_INTT_ID());
    }

    private void disableAccount(String userId, String orgId) {
        accountRepository.findByUserIdAndOrgId(userId, AuthText.org(orgId)).ifPresent(a -> {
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
        authCurrentUser.requireHrAdmin();
        AuthAccount account = accountInHrCompany(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Account not found."));
        account.setLocked(false);
        account.setFailedCount(0);
        accountRepository.save(account);
    }

    /** Creates accounts (no password, approved) for every employee of every company that has none yet (startup). */
    @Transactional
    public int provisionMissingAccounts() {
        return provisionMissing(userRepository.findAll());
    }

    /** Same, limited to the signed-in HR admin's company (UMS "Update" button). */
    @Transactional
    public int provisionMissingAccountsForMyCompany() {
        authCurrentUser.requireHrAdmin();
        return provisionMissing(userRepository.findByOrganization_Id(authCurrentUser.hrOrgId()));
    }

    private int provisionMissing(List<User> users) {
        int created = 0;
        for (User user : users) {
            if (AuthText.isBlank(user.getLoginId()) || user.getOrganization() == null) continue;
            if (accountRepository.findByUserIdAndOrgId(user.getLoginId(), user.getOrganization().getId()).isEmpty()) {
                localAuthService.provisionFromUser(user);
                created++;
            }
        }
        return created;
    }

    /** Account with this login ID in the signed-in HR admin's company. */
    private Optional<AuthAccount> accountInHrCompany(String userId) {
        String hrOrg = authCurrentUser.hrOrgId();
        return accountRepository.findByUserIdIgnoreCase(AuthText.trim(AuthText.nvl(userId, ""))).stream()
                .filter(a -> a.getOrgId().equals(hrOrg))
                .findFirst()
                .or(() -> localAuthService.resolve(userId, hrOrg).filter(a -> a.getOrgId().equals(hrOrg)));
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
}
