package com.kosign.bizweb_lms.service.auth;

import com.kosign.bizweb_lms.model.User;
import com.kosign.bizweb_lms.model.status.Role;
import com.kosign.bizweb_lms.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * On startup:
 * <ol>
 *   <li>creates a login account (approved, no password yet) for every employee that has none, and</li>
 *   <li>if {@code app.auth.bootstrap-admin-password} is set, gives every HR admin that still has no
 *       password that value as a temporary password (they must change it at first sign-in).</li>
 * </ol>
 * Employees without a password set one with "Forgot password" (email code) or get a temporary
 * password from HR.
 */
@Component
@RequiredArgsConstructor
public class AuthAccountBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthAccountBootstrap.class);

    private final LocalAuthService localAuthService;
    private final AuthAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final CompanyService companyService;
    private final com.kosign.bizweb_lms.service.role.RoleService roleService;

    /** Comma-separated login IDs that may manage all companies (organization management). */
    @Value("${app.platform.admin-ids:}")
    private String platformAdminIds;

    @Value("${app.auth.bootstrap-admin-password:}")
    private String bootstrapAdminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int companies = companyService.backfillExistingCompanies();
        if (companies > 0) {
            log.info("Gave {} existing companies a company code and ACTIVE status.", companies);
        }
        markPlatformAdmins();
        int roleSets = roleService.ensureDefaultRolesForAllCompanies();
        if (roleSets > 0) {
            log.info("Created the built-in roles for {} companies.", roleSets);
        }

        int created = localAuthService.provisionMissingAccounts();
        if (created > 0) {
            log.info("Created {} login accounts for existing employees (no password yet).", created);
        }

        if (bootstrapAdminPassword == null || bootstrapAdminPassword.isBlank()) {
            return;
        }
        LocalAuthService.validatePasswordStrength(bootstrapAdminPassword);
        int seeded = 0;
        for (User hr : userRepository.findAllByRoles(Role.HR_ADMIN)) {
            if (hr.getBizplayId() == null || hr.getOrganization() == null) continue;
            var account = accountRepository.findByUserIdAndOrgId(hr.getBizplayId(), hr.getOrganization().getId());
            if (account.isPresent() && account.get().getPasswordHash() == null) {
                account.get().setPasswordHash(passwordEncoder.encode(bootstrapAdminPassword));
                account.get().setMustChangePassword(true);
                accountRepository.save(account.get());
                seeded++;
                log.info("HR admin {} can sign in with the bootstrap password; a new password is required at first sign-in.",
                        hr.getBizplayId());
            }
        }
        if (seeded == 0) {
            log.info("app.auth.bootstrap-admin-password is set but every HR admin already has a password; nothing changed.");
        }
    }

    private void markPlatformAdmins() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (String id : platformAdminIds.split(",")) {
            if (!id.isBlank()) ids.add(id.trim().toLowerCase());
        }
        for (var account : accountRepository.findAll()) {
            boolean shouldBe = ids.contains(account.getUserId().toLowerCase());
            if (shouldBe != account.isPlatformAdmin()) {
                account.setPlatformAdmin(shouldBe);
                accountRepository.save(account);
                log.info("Platform admin {}: {}", shouldBe ? "granted to" : "removed from", account.getUserId());
            }
        }
    }
}
