package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.service.AuthCurrentUser;

import com.lsb.hrms.auth.service.LocalAuthService;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.model.PlatformActivity;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Platform admins (the super admins above every company's HR) are a flag on the login account,
 * managed here by other platform admins. The first one is created on the first-run setup page.
 */
@Service
@RequiredArgsConstructor
public class PlatformAdminService {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminService.class);

    private final AuthCurrentUser authCurrentUser;
    private final AuthAccountRepository accountRepository;
    private final OrganizationRepository organizationRepository;
    private final PlatformActivityService activity;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        AuthAccount me = requirePlatformAdmin();
        return accountRepository.findByPlatformAdminTrue().stream()
                .map(a -> view(a, me))
                .toList();
    }

    @Transactional
    public Map<String, Object> grant(String orgId, String userId) {
        AuthAccount me = requirePlatformAdmin();
        AuthAccount account = find(orgId, userId);
        if (!AuthAccount.STATUS_APPROVED.equals(account.getRequestStatus()) || !account.isEnabled()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "This account is not active.");
        }
        Organization company = organizationRepository.findById(account.getOrgId())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
        if (!company.isActive()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The account's company is not active.");
        }
        if (!account.isPlatformAdmin()) {
            requireNamedPerson(account);
            account.setPlatformAdmin(true);
            accountRepository.save(account);
            log.info("Platform admin granted to {} ({}) by {}", account.getUserId(), account.getOrgId(), me.getUserId());
            activity.record(account.getOrgId(), PlatformActivity.ADMIN_GRANT, account.getUserId(), null, null);
        }
        return view(account, me);
    }

    /** Who a login ID belongs to, so the platform admin can check before granting the role. */
    @Transactional(readOnly = true)
    public Map<String, Object> lookup(String orgId, String userId) {
        AuthAccount me = requirePlatformAdmin();
        AuthAccount a = find(orgId, userId);
        Map<String, Object> m = view(a, me);
        m.put("active", AuthAccount.STATUS_APPROVED.equals(a.getRequestStatus()) && a.isEnabled());
        m.put("platformAdmin", a.isPlatformAdmin());
        return m;
    }

    @Transactional
    public void revoke(String orgId, String userId) {
        AuthAccount me = requirePlatformAdmin();
        AuthAccount account = find(orgId, userId);
        if (!account.isPlatformAdmin()) return;
        if (accountRepository.findByPlatformAdminTrue().size() <= 1) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Keep at least one platform admin.");
        }
        account.setPlatformAdmin(false);
        accountRepository.save(account);
        log.info("Platform admin removed from {} ({}) by {}", account.getUserId(), account.getOrgId(), me.getUserId());
        activity.record(account.getOrgId(), PlatformActivity.ADMIN_REVOKE, account.getUserId(), null, null);
    }

    /**
     * One platform admin account per person: it needs a name and its own email (the sign-in code goes there),
     * and no other platform admin may use that email, so a shared account cannot be added twice.
     */
    private void requireNamedPerson(AuthAccount account) {
        if (account.getFullName() == null || account.getFullName().isBlank()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "This account has no name. Platform admins must be named people.");
        }
        String email = account.getEmail();
        if (email == null || email.isBlank()) {
            throw new AuthException(HttpStatus.BAD_REQUEST,
                    "This account has no email address. Platform admins need their own email for the sign-in code.");
        }
        boolean shared = accountRepository.findByPlatformAdminTrue().stream()
                .anyMatch(a -> email.trim().equalsIgnoreCase(a.getEmail() == null ? "" : a.getEmail().trim()));
        if (shared) {
            throw new AuthException(HttpStatus.BAD_REQUEST,
                    "Another platform admin already uses this email. Each platform admin needs their own email.");
        }
    }

    private AuthAccount requirePlatformAdmin() {
        AuthAccount me = authCurrentUser.currentAccount()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        if (!me.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        }
        return me;
    }

    private AuthAccount find(String orgId, String userId) {
        if (orgId == null || orgId.isBlank() || userId == null || userId.isBlank()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Choose a company and enter the login ID.");
        }
        return accountRepository.findByUserIdAndOrgId(userId.trim(), orgId.trim())
                .or(() -> accountRepository.findByUserIdIgnoreCase(userId.trim()).stream()
                        .filter(a -> a.getOrgId().equals(orgId.trim())).findFirst())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "No account with this login ID in that company."));
    }

    private Map<String, Object> view(AuthAccount a, AuthAccount me) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", a.getUserId());
        m.put("orgId", a.getOrgId());
        m.put("companyName", organizationRepository.findById(a.getOrgId()).map(Organization::getName).orElse(null));
        m.put("fullName", a.getFullName());
        m.put("email", a.getEmail());
        m.put("lastLoginAt", a.getLastLoginAt());
        m.put("me", a.getUserId().equals(me.getUserId()) && a.getOrgId().equals(me.getOrgId()));
        return m;
    }
}
