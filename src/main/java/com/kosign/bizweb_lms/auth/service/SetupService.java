package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.platform.service.CompanyService;

import com.kosign.bizweb_lms.common.config.AppProperties;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.auth.model.AuthAccount;
import com.kosign.bizweb_lms.auth.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * First-run setup: while no platform admin exists, the web app shows a setup page where the operator
 * creates the platform's own company and its first platform admin. To keep a stranger who finds a
 * fresh server from taking it over, the page asks for a one-time setup code that is printed only in
 * the server log.
 */
@Service
@RequiredArgsConstructor
public class SetupService {

    private static final Logger log = LoggerFactory.getLogger(SetupService.class);
    private static final Pattern USER_ID = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final AuthAccountRepository accountRepository;
    private final OrganizationRepository organizationRepository;
    private final CompanyService companyService;
    private final SignupService signupService;
    private final AppProperties appProperties;
    private final SecureRandom random = new SecureRandom();

    private volatile String setupCode;

    public boolean setupRequired() {
        return accountRepository.findByPlatformAdminTrue().isEmpty();
    }

    /** At startup: if setup is still needed, create a setup code and print where to use it. */
    public void announceIfSetupRequired() {
        if (!setupRequired()) return;
        String code = currentCode();
        log.warn("""

                ==============================================================
                 CO-HR first-run setup: no platform admin exists yet.
                 Open  {}setup
                 Setup code: {}
                ==============================================================""",
                appProperties.frontendUrl(), code);
    }

    public Map<String, Object> status() {
        return Map.of("setupRequired", setupRequired());
    }

    @Transactional(noRollbackFor = AuthException.class)
    public synchronized Map<String, Object> complete(Map<String, String> body) {
        if (!setupRequired()) {
            throw new AuthException(HttpStatus.CONFLICT, "Setup is already done. Sign in instead.");
        }
        String given = trim(body.get("setupCode")).toUpperCase().replace(" ", "").replace("-", "");
        if (setupCode == null || !MessageDigest.isEqual(
                given.getBytes(StandardCharsets.UTF_8), setupCode.getBytes(StandardCharsets.UTF_8))) {
            throw new AuthException(HttpStatus.FORBIDDEN, "The setup code is wrong. Find it in the server log.");
        }
        String companyName = required(body.get("companyName"), "Company name");
        String userId = required(body.get("userId"), "Login ID");
        String fullName = required(body.get("flnm"), "Full name");
        String email = required(body.get("eml"), "Email").toLowerCase();
        String password = body.get("password");
        if (companyName.length() > 120) throw bad("Company name is too long.");
        if (!USER_ID.matcher(userId).matches()) throw bad("ID must be 3-100 characters: letters, numbers, . _ - @");
        if (!EMAIL.matcher(email).matches()) throw bad("Enter a valid email address.");
        LocalAuthService.validatePasswordStrength(password);
        signupService.assertLoginIdAvailable(userId, "");

        Organization company = companyService.createCompanyWithAdmin(companyName, null, null,
                userId, fullName, email, null, password, false);
        // The platform's own company: nobody above to approve it.
        company.setStatus(Organization.STATUS_ACTIVE);
        company.setApprovedAt(LocalDateTime.now());
        organizationRepository.save(company);
        AuthAccount account = accountRepository.findByUserIdAndOrgId(userId, company.getId()).orElseThrow();
        account.setPlatformAdmin(true);
        accountRepository.save(account);
        setupCode = null;
        log.info("First-run setup done: platform admin {} in company {} ({}).", userId, company.getName(), company.getId());
        return Map.of("userId", userId, "companyName", company.getName(), "companyCode", company.getCode());
    }

    private synchronized String currentCode() {
        if (setupCode == null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i == 4) sb.append('-');
                sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            setupCode = sb.toString().replace("-", "");
            return sb.toString();
        }
        return setupCode.substring(0, 4) + "-" + setupCode.substring(4);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String required(String value, String label) {
        String v = trim(value);
        if (v.isEmpty()) throw bad(label + " is required.");
        return v;
    }

    private static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }
}
