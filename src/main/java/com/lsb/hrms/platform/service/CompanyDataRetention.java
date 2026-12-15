package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.model.PlatformActivity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Data retention for closed companies. Once a company has been closed for app.company.retention-days, the
 * personal data of its people is anonymised: names, contact details, photos, dates of birth, addresses,
 * emergency contacts, free-text leave reasons and attachments, and every sign-in (password, authenticator,
 * login ID). Non-personal records (units, leave dates, attendance times) stay, so totals still add up.
 * The company itself keeps its name and code; its contact details and logo are removed.
 */
@Component
public class CompanyDataRetention {

    private static final Logger log = LoggerFactory.getLogger(CompanyDataRetention.class);

    private final OrganizationRepository organizationRepository;
    private final PlatformActivityService activity;
    private final com.lsb.hrms.platform.repository.CompanyRetentionRepository retention;
    private final TransactionTemplate tx;
    private final int retentionDays;

    public CompanyDataRetention(OrganizationRepository organizationRepository, PlatformActivityService activity,
                                com.lsb.hrms.platform.repository.CompanyRetentionRepository retention, TransactionTemplate tx,
                                @Value("${app.company.retention-days:30}") int retentionDays) {
        this.organizationRepository = organizationRepository;
        this.activity = activity;
        this.retention = retention;
        this.tx = tx;
        this.retentionDays = retentionDays;
    }

    /** True when the company was closed more than the retention period ago and is not anonymised yet. */
    static boolean isDue(Organization o, LocalDateTime now, int retentionDays) {
        return Organization.STATUS_CLOSED.equals(o.getStatus())
                && o.getClosedAt() != null
                && o.getDataDeletedAt() == null
                && o.getClosedAt().plusDays(retentionDays).isBefore(now);
    }

    /** Every night: anonymise the closed companies whose retention period is over, each in its own transaction. */
    @Scheduled(cron = "${app.company.retention-cron:0 15 4 * * ?}")
    public void run() {
        LocalDateTime now = LocalDateTime.now();
        List<Organization> due = organizationRepository.findAll().stream()
                .filter(o -> isDue(o, now, retentionDays))
                .toList();
        for (Organization o : due) {
            try {
                tx.executeWithoutResult(s -> anonymise(o.getId()));
            } catch (RuntimeException e) {
                log.error("Could not anonymise closed company {}: {}", o.getId(), e.getMessage());
            }
        }
    }

    void anonymise(String orgId) {
        Organization company = organizationRepository.findById(orgId).orElseThrow();
        if (!isDue(company, LocalDateTime.now(), retentionDays)) return; // reopened or done meanwhile

        int leaves = retention.clearLeaveTexts(orgId);
        int people = retention.anonymisePeople(orgId);
        int accounts = retention.anonymiseAccounts(orgId, AuthAccount.STATUS_REMOVED);

        company.setContactEmail(null);
        company.setContactPhone(null);
        company.setAddress(null);
        company.setLogo(null);
        company.setIcon(null);
        company.setDataDeletedAt(LocalDateTime.now());
        organizationRepository.save(company);
        activity.record(orgId, PlatformActivity.DATA_DELETED, null, null,
                "retention of " + retentionDays + " days ended: " + people + " employees, " + accounts
                        + " sign-ins and " + leaves + " leave requests anonymised");
        log.info("Closed company {} anonymised: {} employees, {} accounts", orgId, people, accounts);
    }
}
