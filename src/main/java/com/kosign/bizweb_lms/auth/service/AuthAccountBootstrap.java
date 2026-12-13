package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.platform.service.CompanyService;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * On startup: gives existing companies a code and status, makes sure every company has its built-in
 * roles, and creates a login account (approved, no password yet) for every employee that has none.
 * Employees without a password set one with "Forgot password" (email code).
 *
 * <p>Platform admins are not configured here: they are stored on the account and managed in the app
 * ({@link PlatformAdminService}); the very first one is created on the first-run setup page.
 */
@Component
@RequiredArgsConstructor
public class AuthAccountBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthAccountBootstrap.class);

    private final AccountAdminService accountAdminService;
    private final CompanyService companyService;
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;
    private final SetupService setupService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int companies = companyService.backfillExistingCompanies();
        if (companies > 0) {
            log.info("Gave {} existing companies a company code and ACTIVE status.", companies);
        }
        int roleSets = roleService.ensureDefaultRolesForAllCompanies();
        if (roleSets > 0) {
            log.info("Created the built-in roles for {} companies.", roleSets);
        }
        int created = accountAdminService.provisionMissingAccounts();
        if (created > 0) {
            log.info("Created {} login accounts for existing employees (no password yet).", created);
        }
        setupService.announceIfSetupRequired();
    }
}
