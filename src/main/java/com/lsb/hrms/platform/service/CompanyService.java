package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.service.AuthCodes;
import com.lsb.hrms.auth.service.SignupService;
import com.lsb.hrms.auth.service.AuthCurrentUser;

import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.auth.service.AuthText;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.CompanyRoleRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.leave.model.LeaveBalance;
import com.lsb.hrms.leave.model.LeaveType;
import com.lsb.hrms.leave.repository.LeaveBalanceRepository;
import com.lsb.hrms.leave.repository.LeaveTypeRepository;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.schedule.repository.HourSetRepository;

import com.lsb.hrms.common.tenant.CompanySettings;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.device.model.MultiDevice;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.common.util.DateUtils;
import com.lsb.hrms.auth.service.EmailService;
import com.lsb.hrms.platform.model.PlatformActivity;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

import static com.lsb.hrms.auth.service.AuthText.isBlank;
import static com.lsb.hrms.auth.service.AuthText.nvl;
import static com.lsb.hrms.auth.service.AuthText.trim;

/**
 * Company self-registration and platform approval.
 * <ol>
 *   <li>The company's first HR admin confirms their email with a code and registers the company
 *       (company + "General" department + HR admin login are created, status PENDING).</li>
 *   <li>A platform admin approves (ACTIVE) or rejects it. Until then nobody in it can sign in.</li>
 *   <li>Once active, HR shares the company code; employees use it on the employee sign-up page.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class CompanyService {

    private static final Logger log = LoggerFactory.getLogger(CompanyService.class);
    static final String SIGNUP_SCOPE = "COMPANY_SIGNUP";
    private static final String PURPOSE_COMPANY_SIGNUP = "COMPANY_SIGNUP";
    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final PlatformActivityService activity;
    private final AuthCodes authCodes;

    private final SignupService signupService;

    private final AuthCurrentUser authCurrentUser;
    private final OrganizationRepository organizationRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final AuthAccountRepository accountRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final HourSetRepository hourSetRepository;
    private final CompanySettings companySettings;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final com.lsb.hrms.employee.service.RoleService roleService;
    private final CompanyRoleRepository roleRepository;
    private final SecureRandom random = new SecureRandom();


    // ------------------------------------------------------------ registration

    /** Step 1: email a code to the person registering the company. */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> sendSignupCode(String email, String name) {
        String e = normalizeEmail(email);
        authCodes.issueCode(e, SIGNUP_SCOPE, PURPOSE_COMPANY_SIGNUP, e, nvl(trim(name), e));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eml", AuthText.maskEmail(e));
        return m;
    }

    /** Step 2: create the company (PENDING), its first department and its HR admin. */
    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> registerCompany(Map<String, String> body) {
        String companyName = required(body.get("companyName"), "Company name");
        String companyPhone = trim(body.get("companyPhone"));
        String companyAddress = trim(body.get("companyAddress"));
        String adminId = required(body.get("userId"), "Admin ID");
        String adminName = required(body.get("flnm"), "Admin full name");
        String adminEmail = normalizeEmail(body.get("eml"));
        String adminPhone = trim(body.get("clph_NO"));
        String password = body.get("password");
        String code = body.get("otpCode");

        if (!USER_ID_PATTERN.matcher(adminId).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "ID must be 3-100 characters: letters, numbers, . _ - @");
        }
        if (companyName.length() > 120) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Company name is too long.");
        }
        LocalAuthService.validatePasswordStrength(password);
        signupService.assertLoginIdAvailable(adminId, "");
        // Check the code last so a typo elsewhere does not burn it.
        authCodes.verifyCode(adminEmail, SIGNUP_SCOPE, code);

        Organization company = createCompanyWithAdmin(companyName, companyPhone, companyAddress,
                adminId, adminName, adminEmail, adminPhone, password, false);
        notifyPlatformAdmins(company, adminName);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("companyName", company.getName());
        m.put("companyCode", company.getCode());
        m.put("status", company.getStatus());
        m.put("userId", adminId);
        return m;
    }

    /**
     * Creates a company (waiting for platform approval) with its "General" department and its first HR admin.
     *
     * @param temporaryPassword true: the admin must choose a new password at first sign-in
     */
    public Organization createCompanyWithAdmin(String companyName, String companyPhone, String companyAddress,
                                                String adminId, String adminName, String adminEmail,
                                                String adminPhone, String password, boolean temporaryPassword) {
        Organization company = new Organization();
        company.setId(newOrganizationId());
        company.setName(companyName);
        company.setCode(newCompanyCode(companyName));
        company.setStatus(Organization.STATUS_PENDING);
        company.setContactEmail(adminEmail);
        company.setContactPhone(isBlank(companyPhone) ? adminPhone : companyPhone);
        company.setAddress(companyAddress);
        company.setCreatedAt(LocalDateTime.now());
        organizationRepository.save(company);

        Department general = new Department();
        general.setName("General");
        general.setDepartmentCode("GENERAL");
        general.setOrganization(company);
        departmentRepository.save(general);

        User admin = new User();
        admin.setLoginId(adminId);
        admin.setName(adminName);
        admin.setFullName(adminName);
        admin.setEmail(adminEmail);
        admin.setPhone(adminPhone);
        admin.setPosition("HR Admin");
        admin.setOrganization(company);
        admin.setDepartment(general);
        admin.setActiveStatus("Y");
        admin.setAvailableChecking("N");
        admin.setMultiDevices(MultiDevice.OFF);
        admin.setJobType("NON_SW"); // the company's starting default job type
        admin.setRoles(new HashSet<>(Set.of(Role.HR_ADMIN)));
        // built-in roles plus the organization roles (Group Admin ... Team Leader)
        roleService.ensureOrganizationRoles(company.getId());
        admin.setDefault_work_hour(companySettings.defaultHourSet(company.getId()));
        userRepository.save(admin);
        roleService.assign(admin, roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(company.getId(), Role.HR_ADMIN)
                .orElseThrow().getId());
        userRepository.save(admin);
        initializeLeaveBalances(admin);

        AuthAccount account = new AuthAccount();
        account.setUserId(adminId);
        account.setOrgId(company.getId());
        account.setFullName(adminName);
        account.setEmail(adminEmail);
        account.setPhone(adminPhone);
        account.setPhoneCountryCode("+855");
        account.setDeptCode(general.getDepartmentCode());
        account.setDeptName(general.getName());
        account.setPosition("HR Admin");
        account.setPasswordHash(passwordEncoder.encode(password));
        account.setEnabled(true);
        account.setRequestStatus(AuthAccount.STATUS_APPROVED);
        account.setMustChangePassword(temporaryPassword);

        accountRepository.save(account);
        return company;
    }

    // --------------------------------------------------------------- platform

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCompanies(String status) {
        requirePlatformAdmin();
        List<Organization> companies = isBlank(status)
                ? organizationRepository.findAllByOrderByCreatedAtDesc()
                : organizationRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase());
        return companies.stream().map(this::toCompanyView).toList();
    }

    @Transactional
    public Map<String, Object> approveCompany(String orgId) {
        requirePlatformAdmin();
        Organization company = findCompany(orgId);
        if (!Organization.STATUS_PENDING.equals(company.getStatus()) && !Organization.STATUS_REJECTED.equals(company.getStatus())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Only pending or rejected companies can be approved.");
        }
        company.setStatus(Organization.STATUS_ACTIVE);
        company.setApprovedAt(LocalDateTime.now());
        company.setRejectReason(null);
        organizationRepository.save(company);
        activity.record(company.getId(), PlatformActivity.APPROVE, null, null, null);
        mailCompanyAdmins(company, "Your company is approved on E-HRMS",
                "Good news: " + company.getName() + " has been approved.\n\n"
                        + "You can now sign in to E-HRMS with your ID and password.\n"
                        + "Share this company code with your employees so they can sign up: " + company.getCode() + "\n");
        return toCompanyView(company);
    }

    @Transactional
    public Map<String, Object> rejectCompany(String orgId, String reason) {
        requirePlatformAdmin();
        Organization company = findCompany(orgId);
        if (!Organization.STATUS_PENDING.equals(company.getStatus())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Only pending companies can be rejected. Suspend an active company instead.");
        }
        requireReason(reason);
        company.setStatus(Organization.STATUS_REJECTED);
        company.setRejectReason(trim(reason));
        organizationRepository.save(company);
        activity.record(company.getId(), PlatformActivity.REJECT, null, reason, null);
        mailCompanyAdmins(company, "Your E-HRMS company registration",
                "Your registration for " + company.getName() + " was not approved."
                        + (isBlank(reason) ? "" : "\nReason: " + reason.trim()) + "\n");
        return toCompanyView(company);
    }

    /**
     * One page of companies, newest first, for the platform list. {@code status} is optional (ACTIVE, PENDING,
     * SUSPENDED, REJECTED); {@code q} searches name, code and contact email.
     */
    @Transactional(readOnly = true)
    public com.lsb.hrms.common.response.PagedResponse<Map<String, Object>> searchCompanies(String status, String q, int page, int size) {
        requirePlatformAdmin();
        String s = isBlank(status) ? null : status.trim().toUpperCase();
        String like = isBlank(q) ? null : "%" + q.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        org.springframework.data.domain.Page<Organization> result = organizationRepository.search(s, like,
                org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100))));
        return new com.lsb.hrms.common.response.PagedResponse<>(
                result.getContent().stream().map(this::toCompanyView).toList(),
                new com.lsb.hrms.common.response.Pagination(result));
    }

    /**
     * Company detail for the platform admin: the list fields plus activity figures and the organization
     * structure (units, unit heads, head count). No personal HR data (leave, salary, attendance).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> companyDetail(String orgId) {
        requirePlatformAdmin();
        Organization o = findCompany(orgId);
        Map<String, Object> m = toCompanyView(o);
        m.put("activeEmployeeCount", userRepository.countActiveByOrganization(o.getId()));
        m.put("activeUsers30d", accountRepository.countByOrgIdAndLastLoginAtGreaterThanEqual(o.getId(), LocalDateTime.now().minusDays(30)));
        m.put("lastActivityAt", accountRepository.findFirstByOrgIdAndLastLoginAtNotNullOrderByLastLoginAtDesc(o.getId())
                .map(AuthAccount::getLastLoginAt).orElse(null));
        m.put("units", orgUnits(o.getId()));
        return m;
    }

    /** The company's units as a flat list (parentId links them into a tree), with head name and head count. */
    private List<Map<String, Object>> orgUnits(String orgId) {
        List<com.lsb.hrms.org.model.Department> units = departmentRepository.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId);
        Map<Long, Long> headcount = new HashMap<>();
        for (Object[] row : userRepository.countActiveByDepartment(orgId)) {
            headcount.put((Long) row[0], (Long) row[1]);
        }
        List<Long> headIds = units.stream().map(com.lsb.hrms.org.model.Department::getHeadUserId).filter(Objects::nonNull).distinct().toList();
        Map<Long, String> headNames = new HashMap<>();
        userRepository.findAllById(headIds).stream()
                .filter(u -> u.getOrganization() != null && orgId.equals(u.getOrganization().getId()))
                .forEach(u -> headNames.put(u.getId(), u.getFullName()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (com.lsb.hrms.org.model.Department d : units) {
            Map<String, Object> u = new LinkedHashMap<>();
            u.put("id", d.getId());
            u.put("parentId", d.getParent() != null ? d.getParent().getId() : null);
            u.put("code", d.getDepartmentCode());
            u.put("name", d.getName());
            u.put("type", d.getUnitType() != null ? d.getUnitType().name() : null);
            u.put("active", d.getActive() == null || d.getActive());
            u.put("headName", d.getHeadUserId() == null ? null : headNames.get(d.getHeadUserId()));
            u.put("headcount", headcount.getOrDefault(d.getId(), 0L));
            out.add(u);
        }
        return out;
    }

    /** Platform admin edits a company's name, code or contact details. */
    @Transactional
    public Map<String, Object> updateCompany(String orgId, Map<String, Object> body) {
        requirePlatformAdmin();
        Organization company = findCompany(orgId);
        Map<String, String> before = editable(company);
        String name = text(body, "name");
        if (name != null) {
            if (name.isBlank()) throw new AuthException(HttpStatus.BAD_REQUEST, "Company name is required.");
            if (name.length() > 120) throw new AuthException(HttpStatus.BAD_REQUEST, "Company name is too long.");
            company.setName(name.trim());
        }
        String code = text(body, "code");
        if (code != null && !code.trim().equalsIgnoreCase(nvl(company.getCode(), ""))) {
            String c = code.trim().toUpperCase();
            if (!c.matches("^[A-Z0-9-]{4,40}$")) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Company code must be 4-40 letters, numbers or -.");
            }
            if (organizationRepository.existsByCodeIgnoreCase(c)) {
                throw new AuthException(HttpStatus.CONFLICT, "This company code is already used.");
            }
            company.setCode(c);
        }
        if (body.containsKey("contactEmail")) {
            String e = text(body, "contactEmail");
            company.setContactEmail(isBlank(e) ? null : normalizeEmail(e));
        }
        if (body.containsKey("contactPhone")) company.setContactPhone(trim(text(body, "contactPhone")));
        if (body.containsKey("address")) company.setAddress(trim(text(body, "address")));
        organizationRepository.save(company);
        Map<String, String> after = editable(company);
        List<String> changes = new ArrayList<>();
        before.forEach((k, v) -> {
            if (!Objects.equals(v, after.get(k))) changes.add(k + ": " + nvl(v, "-") + " -> " + nvl(after.get(k), "-"));
        });
        if (!changes.isEmpty()) activity.record(company.getId(), PlatformActivity.EDIT, null, null, String.join("; ", changes));
        return toCompanyView(company);
    }

    /** Blocks every sign-in and API call of the company until reactivated. */
    @Transactional
    public Map<String, Object> suspendCompany(String orgId, String reason) {
        requirePlatformAdmin();
        Organization company = findCompany(orgId);
        if (company.getId().equals(authCurrentUser.hrOrgId())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "You cannot suspend your own company.");
        }
        if (!company.isActive()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Only active companies can be suspended.");
        }
        requireReason(reason);
        company.setStatus(Organization.STATUS_SUSPENDED);
        company.setRejectReason(trim(reason));
        organizationRepository.save(company);
        activity.record(company.getId(), PlatformActivity.SUSPEND, null, reason, null);
        mailCompanyAdmins(company, "Your E-HRMS access is suspended",
                "E-HRMS access for " + company.getName() + " has been suspended."
                        + (isBlank(reason) ? "" : "\nReason: " + reason.trim()) + "\nContact support for help.\n");
        return toCompanyView(company);
    }

    @Transactional
    public Map<String, Object> reactivateCompany(String orgId) {
        requirePlatformAdmin();
        Organization company = findCompany(orgId);
        if (!Organization.STATUS_SUSPENDED.equals(company.getStatus())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Only suspended companies can be reactivated.");
        }
        company.setStatus(Organization.STATUS_ACTIVE);
        company.setRejectReason(null);
        organizationRepository.save(company);
        activity.record(company.getId(), PlatformActivity.REACTIVATE, null, null, null);
        mailCompanyAdmins(company, "Your E-HRMS access is restored",
                "E-HRMS access for " + company.getName() + " has been restored. You can sign in again.\n");
        return toCompanyView(company);
    }

    /** Counts for the platform dashboard cards. */
    @Transactional(readOnly = true)
    public Map<String, Object> companyStats() {
        requirePlatformAdmin();
        long active = 0, pending = 0, suspended = 0, rejected = 0;
        for (Organization o : organizationRepository.findAll()) {
            if (o.isActive()) active++;
            else if (Organization.STATUS_PENDING.equals(o.getStatus())) pending++;
            else if (Organization.STATUS_SUSPENDED.equals(o.getStatus())) suspended++;
            else if (Organization.STATUS_REJECTED.equals(o.getStatus())) rejected++;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("active", active);
        m.put("pending", pending);
        m.put("suspended", suspended);
        m.put("rejected", rejected);
        m.put("employees", userRepository.count());
        // Platform overview: who signed in lately, and new sign-ups per week (last 12 weeks, oldest first)
        LocalDateTime now = LocalDateTime.now();
        m.put("activeUsers30d", accountRepository.countByLastLoginAtGreaterThanEqual(now.minusDays(30)));
        java.time.LocalDate thisWeek = now.toLocalDate().with(java.time.DayOfWeek.MONDAY);
        java.time.LocalDate first = thisWeek.minusWeeks(11);
        long[] perWeek = new long[12];
        for (Organization o : organizationRepository.findByCreatedAtGreaterThanEqual(first.atStartOfDay())) {
            if (o.getCreatedAt() == null) continue;
            int i = (int) java.time.temporal.ChronoUnit.WEEKS.between(first, o.getCreatedAt().toLocalDate().with(java.time.DayOfWeek.MONDAY));
            if (i >= 0 && i < 12) perWeek[i]++;
        }
        List<Map<String, Object>> weeks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Map<String, Object> w = new LinkedHashMap<>();
            w.put("weekStart", first.plusWeeks(i).toString());
            w.put("count", perWeek[i]);
            weeks.add(w);
        }
        m.put("signupsByWeek", weeks);
        return m;
    }

    private Organization findCompany(String orgId) {
        return organizationRepository.findById(nvl(orgId, ""))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
    }

    private static String text(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : v.toString();
    }

    // ------------------------------------------------------------- HR's company

    /** The signed-in user's company, including the code HR shares with employees. */
    @Transactional(readOnly = true)
    public Map<String, Object> myCompany() {
        String orgId = authCurrentUser.hrOrgId();
        Organization company = organizationRepository.findById(orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", company.getId());
        m.put("name", company.getName());
        m.put("code", company.getCode());
        m.put("status", company.isActive() ? Organization.STATUS_ACTIVE : company.getStatus());
        return m;
    }

    /** Gives existing companies (created before company sign-up) a code and ACTIVE status. */
    @Transactional
    public int backfillExistingCompanies() {
        int updated = 0;
        for (Organization o : organizationRepository.findAll()) {
            boolean changed = false;
            if (o.getStatus() == null) {
                o.setStatus(Organization.STATUS_ACTIVE);
                changed = true;
            }
            if (isBlank(o.getCode())) {
                o.setCode(newCompanyCode(nvl(o.getName(), o.getId())));
                changed = true;
            }
            if (changed) {
                organizationRepository.save(o);
                updated++;
            }
        }
        return updated;
    }

    // ---------------------------------------------------------------- helpers

    private void requirePlatformAdmin() {
        if (authCurrentUser.currentPrincipal().isEmpty()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        }
        if (!authCurrentUser.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        }
    }

    /** Reject and suspend are emailed and kept in the activity record, so they need a reason. */
    private static void requireReason(String reason) {
        if (isBlank(reason)) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Give a reason. It is sent to the company admin and kept in the record.");
        }
        if (reason.trim().length() > 1000) throw new AuthException(HttpStatus.BAD_REQUEST, "The reason is too long.");
    }

    /** The editable fields, blank as null, so "empty" and "not set" are not recorded as a change. */
    private static Map<String, String> editable(Organization o) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("name", blankToNull(o.getName()));
        m.put("code", blankToNull(o.getCode()));
        m.put("contactEmail", blankToNull(o.getContactEmail()));
        m.put("contactPhone", blankToNull(o.getContactPhone()));
        m.put("address", blankToNull(o.getAddress()));
        return m;
    }

    private static String blankToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private Map<String, Object> toCompanyView(Organization o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        // The platform admin's own company (it cannot be suspended)
        m.put("mine", o.getId().equals(authCurrentUser.hrOrgId()));
        m.put("name", o.getName());
        m.put("code", o.getCode());
        m.put("status", o.isActive() ? Organization.STATUS_ACTIVE : o.getStatus());
        m.put("contactEmail", o.getContactEmail());
        m.put("contactPhone", o.getContactPhone());
        m.put("address", o.getAddress());
        m.put("reason", o.getRejectReason());
        m.put("createdAt", o.getCreatedAt());
        m.put("approvedAt", o.getApprovedAt());
        m.put("employeeCount", userRepository.countByOrganization_Id(o.getId()));
        List<Map<String, Object>> admins = new ArrayList<>();
        accountRepository.findByOrgId(o.getId()).stream()
                .filter(a -> userRepository.findByLoginIdAndOrganization_Id(a.getUserId(), o.getId())
                        .map(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN)).orElse(false))
                .forEach(a -> {
                    if (admins.isEmpty()) {
                        m.put("adminId", a.getUserId());
                        m.put("adminName", a.getFullName());
                        m.put("adminEmail", a.getEmail());
                    }
                    Map<String, Object> ad = new LinkedHashMap<>();
                    ad.put("userId", a.getUserId());
                    ad.put("fullName", a.getFullName());
                    ad.put("email", a.getEmail());
                    ad.put("active", a.isEnabled() && AuthAccount.STATUS_APPROVED.equals(a.getRequestStatus()));
                    admins.add(ad);
                });
        // Every HR admin, so the platform admin can choose whose password to reset
        m.put("admins", admins);
        return m;
    }

    private void notifyPlatformAdmins(Organization company, String adminName) {
        for (AuthAccount pa : accountRepository.findByPlatformAdminTrue()) {
            if (isBlank(pa.getEmail())) continue;
            try {
                emailService.sendEmail(pa.getEmail(), "New company registration: " + company.getName(),
                        "A new company is waiting for approval on E-HRMS.\n\n"
                                + "Company: " + company.getName() + "\n"
                                + "Admin: " + adminName + " <" + company.getContactEmail() + ">\n\n"
                                + "Review it in E-HRMS under Organizations.\n");
            } catch (Exception e) {
                log.warn("Could not notify platform admin {} about company {}: {}", pa.getUserId(), company.getId(), e.getMessage());
            }
        }
    }

    private void mailCompanyAdmins(Organization company, String subject, String body) {
        Set<String> sent = new HashSet<>();
        if (!isBlank(company.getContactEmail())) sent.add(company.getContactEmail().toLowerCase());
        for (String to : sent) {
            try {
                emailService.sendEmail(to, subject, body);
            } catch (Exception e) {
                log.warn("Could not email company {}: {}", company.getId(), e.getMessage());
            }
        }
    }

    private void initializeLeaveBalances(User user) {
        int year = DateUtils.getCurrentYear();
        for (LeaveType leaveType : companySettings.leaveTypesFor(CompanySettings.orgOf(user))) {
            leaveBalanceRepository.save(LeaveBalance.builder()
                    .user(user)
                    .leaveType(leaveType)
                    .year(year)
                    .balanceDay(companySettings.defaultDays(CompanySettings.orgOf(user), leaveType))
                    .build());
        }
    }

    private String newOrganizationId() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        String id;
        do {
            StringBuilder sb = new StringBuilder("ORG_");
            for (int i = 0; i < 8; i++) sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            id = sb.toString();
        } while (organizationRepository.existsById(id));
        return id;
    }

    /** e.g. "Kosign Co., Ltd." -> KOSIGN-4821 */
    private String newCompanyCode(String name) {
        String letters = name.toUpperCase().replaceAll("[^A-Z0-9]", "");
        String prefix = letters.isEmpty() ? "CO" : letters.substring(0, Math.min(6, letters.length()));
        String code;
        do {
            code = prefix + "-" + (1000 + random.nextInt(9000));
        } while (organizationRepository.existsByCodeIgnoreCase(code));
        return code;
    }

    private static String normalizeEmail(String email) {
        String e = trim(email);
        if (isBlank(e) || !EMAIL_PATTERN.matcher(e).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "A valid email is required.");
        }
        return e.toLowerCase();
    }

    private static String required(String value, String label) {
        if (isBlank(value)) throw new AuthException(HttpStatus.BAD_REQUEST, label + " is required.");
        return value.trim();
    }
}
