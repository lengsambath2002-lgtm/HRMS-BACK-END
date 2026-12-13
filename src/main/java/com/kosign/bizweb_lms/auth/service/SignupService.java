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

/** Employee sign-up with a company code, and the company and department lookups the sign-up page uses. */
@Service
@RequiredArgsConstructor
public class SignupService {

    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private final AuthAccountRepository accountRepository;
    private final OtpTokenRepository otpRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final SecureRandom random = new SecureRandom();
    private static final String PURPOSE_EMPLOYEE_SIGNUP = "EMPLOYEE_SIGNUP";
    private static final String PURPOSE_EMAIL_PROOF = "EMAIL_VERIFIED";
    private static final int EMAIL_PROOF_MINUTES = 30;
    private final AuthCodes authCodes;

    /** Employee self sign-up. Creates a request that HR approves in UMS. */
    @Transactional
    public Map<String, Object> register(Map<String, String> body) {
        String userId = AuthText.trim(body.get("userId"));
        String fullName = AuthText.trim(body.get("flnm"));
        String email = AuthText.trim(body.get("eml"));
        String phone = AuthText.trim(body.get("clph_NO"));
        String deptCode = AuthText.trim(body.get("dvsn_CD"));
        String position = AuthText.trim(body.get("jbcl_NM"));
        String empNo = AuthText.trim(body.get("emp_NO"));

        if (AuthText.isBlank(userId) || !USER_ID_PATTERN.matcher(userId).matches())
            throw new AuthException(HttpStatus.BAD_REQUEST, "ID must be 3-100 characters: letters, numbers, . _ - @");
        if (AuthText.isBlank(fullName)) throw new AuthException(HttpStatus.BAD_REQUEST, "Full name is required.");
        if (AuthText.isBlank(email) || !EMAIL_PATTERN.matcher(email).matches())
            throw new AuthException(HttpStatus.BAD_REQUEST, "A valid email is required.");
        if (AuthText.isBlank(deptCode)) throw new AuthException(HttpStatus.BAD_REQUEST, "Department is required.");

        Organization company = companyForSignUp(body);
        String orgId = company.getId();
        Department department = departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(deptCode, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown department."));

        // Login IDs are unique across all companies, so sign-in does not need to know the company.
        assertLoginIdAvailable(userId, orgId);
        Optional<AuthAccount> existing = accountRepository.findByUserIdAndOrgId(userId, orgId);
        assertSignupEmailFree(email, orgId, userId);
        // Checked last so a mistake elsewhere does not use up the proof.
        if (AuthText.isBlank(body.get("emailToken"))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Verify your email first.");
        }
        try {
            authCodes.verifyCode(email.toLowerCase(java.util.Locale.ROOT), signupScope(orgId), body.get("emailToken"));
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
        account.setPosition(AuthText.isBlank(position) ? "Staff" : position);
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
        payload.put("eml", AuthText.maskEmail(email));
        payload.put("isUsed", AuthAccount.STATUS_PENDING);
        payload.put("companyName", company.getName());
        return payload;
    }

    /** Company the employee is joining: by company code (normal case) or legacy organization ID. */
    private Organization companyForSignUp(Map<String, String> body) {
        String code = AuthText.trim(body.get("companyCode"));
        Organization company;
        if (!AuthText.isBlank(code)) {
            company = organizationRepository.findByCodeIgnoreCase(code)
                    .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown company code. Ask your HR for it."));
        } else {
            String orgId = AuthText.org(body.get("use_intt_id") != null ? body.get("use_intt_id") : body.get("useInttId"));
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

    /** Codes and proofs of an employee sign-up are kept per company and email. */
    private static String signupScope(String orgId) {
        String s = "EMP_SIGNUP:" + orgId;
        return s.length() > 50 ? s.substring(0, 50) : s;
    }

    private static String signupEmail(String email) {
        String e = AuthText.trim(email);
        if (AuthText.isBlank(e) || !EMAIL_PATTERN.matcher(e).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "A valid email is required.");
        }
        return e.toLowerCase(java.util.Locale.ROOT);
    }

    /** Sign-up form: is this ID free? Answers instead of throwing, so the form can show it inline. */
    @Transactional(readOnly = true)
    public Map<String, Object> checkSignupId(String userId, String companyCode) {
        String id = AuthText.trim(AuthText.nvl(userId, ""));
        Map<String, Object> m = new LinkedHashMap<>();
        if (!USER_ID_PATTERN.matcher(id).matches()) {
            m.put("available", false);
            m.put("message", "Use 3-100 characters: letters, numbers, . _ - @");
            return m;
        }
        String orgId = AuthText.isBlank(companyCode) ? "" : organizationRepository.findByCodeIgnoreCase(AuthText.trim(companyCode))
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
        Organization company = companyForSignUp(Map.of("companyCode", AuthText.nvl(AuthText.trim(companyCode), "")));
        String e = signupEmail(email);
        assertSignupEmailFree(e, company.getId(), null);
        authCodes.issueCode(e, signupScope(company.getId()), PURPOSE_EMPLOYEE_SIGNUP, e, AuthText.isBlank(name) ? e : AuthText.trim(name));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eml", AuthText.maskEmail(e));
        return m;
    }

    /**
     * Sign-up form: checks the emailed code and returns a proof that is good for
     * {@value #EMAIL_PROOF_MINUTES} minutes; the sign-up request must carry it.
     */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> verifySignupEmail(String companyCode, String email, String code) {
        Organization company = companyForSignUp(Map.of("companyCode", AuthText.nvl(AuthText.trim(companyCode), "")));
        String e = signupEmail(email);
        String scope = signupScope(company.getId());
        authCodes.verifyCode(e, scope, code);

        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String proof = java.util.HexFormat.of().formatHex(bytes);
        otpRepository.save(OtpToken.builder()
                .userId(e)
                .orgId(scope)
                .codeHash(AuthText.sha256(proof))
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

    /**
     * Departments for the public sign-up form. Only by company code: raw company IDs are not
     * accepted, so nobody can list another company's departments by guessing its ID.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> departmentsByCompanyCode(String companyCode) {
        if (AuthText.isBlank(companyCode)) return List.of();
        return organizationRepository.findByCodeIgnoreCase(companyCode.trim())
                .filter(Organization::isActive)
                .map(company -> departments(company.getId()))
                .orElse(List.of());
    }

    /** Departments of one company (internal; the public form goes through the company code). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> departments(String orgId) {
        if (AuthText.org(orgId) == null) return List.of();
        return departmentRepository.findByOrganizationId(AuthText.org(orgId)).stream()
                .filter(d -> !AuthText.isBlank(d.getDepartmentCode()))
                .sorted(Comparator.comparing(d -> AuthText.nvl(d.getName(), "")))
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
        Organization company = organizationRepository.findByCodeIgnoreCase(AuthText.trim(AuthText.nvl(code, "")))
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
}
