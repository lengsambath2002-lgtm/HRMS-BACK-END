package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.auth.service.LocalAuthService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Employee data lives only in HRMS. "Sync" (UMS "Update" button) makes sure every employee has a
 * login account (approved, no password yet).
 */
@Service
@RequiredArgsConstructor
public class UserSyncService {

    private static final Logger log = LoggerFactory.getLogger(UserSyncService.class);

    private final AccountAdminService accountAdminService;

    /** Creates a login account for every employee that has none; returns how many were created. */
    public int syncLocalAccounts() {
        int created = accountAdminService.provisionMissingAccountsForMyCompany();
        log.info("Local account sync: {} account(s) created", created);
        return created;
    }
}
