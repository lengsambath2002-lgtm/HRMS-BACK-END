package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.auth.service.SignupService;
import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.employee.model.CompanyRole;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.leave.model.LeaveBalance;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveBalanceRepository;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;

import com.kosign.bizweb_lms.common.tenant.CompanySettings;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.device.model.MultiDevice;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.auth.service.LocalAuthService;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.common.util.DateUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Employee records of the signed-in HR admin's company: list, add (with a login and an emailed
 * temporary password), edit, deactivate and reactivate. Everything is limited to HR's own company.
 */
@Service
@RequiredArgsConstructor
public class EmployeeService {

    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._@-]{3,100}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.org.service.AssignmentService> assignments;
    private final UserRepository userRepository;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.overtime.service.JobTypeService> jobTypes;
    private final org.springframework.beans.factory.ObjectProvider<com.kosign.bizweb_lms.overtime.service.OvertimeBalanceService> overtimeBalances;
    private final DepartmentRepository departmentRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final HourSetRepository hourSetRepository;
    private final CompanySettings companySettings;
    private final SignupService signupService;
    private final AccountAdminService accountAdminService;
    private final UserService userService;
    private final RoleService roleService;


    @Transactional
    public List<Map<String, Object>> list(String query, String status, Long departmentId) {
        User hr = requireHr();
        String orgId = hr.getOrganization().getId();
        Map<String, String> logins = accountAdminService.loginStatuses(orgId);
        var roleOfUser = roleService.resolver(orgId); // one roles query for the whole list
        String q = query == null ? "" : query.trim().toLowerCase();
        return userRepository.findByOrganization_IdOrderByIdDesc(orgId).stream()
                .filter(u -> isBlank(status) || status.equalsIgnoreCase(nvl(u.getActiveStatus(), "Y")))
                .filter(u -> departmentId == null || (u.getDepartment() != null && departmentId.equals(u.getDepartment().getId())))
                .filter(u -> q.isEmpty() || contains(u.getFullName(), q) || contains(u.getName(), q) || contains(u.getLoginId(), q)
                        || contains(u.getEmail(), q) || contains(u.getInternalId(), q) || contains(u.getPosition(), q))
                .map(u -> {
                    Map<String, Object> v = new LinkedHashMap<>(view(u, logins, roleOfUser.apply(u)));
                    v.put("self", u.getId().equals(hr.getId())); // the signed-in HR person (cannot deactivate themselves)
                    return v;
                })
                .toList();
    }

    @Transactional
    public Map<String, Object> detail(Long id) {
        User user = findInMyCompany(id);
        return view(user, accountAdminService.loginStatuses(user.getOrganization().getId()));
    }

    /** HR adds an employee directly (no sign-up request). A login is created and its temporary password emailed. */
    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        User hr = requireHr();
        Organization company = hr.getOrganization();

        String userId = required(text(body, "userId"), "Login ID");
        if (!USER_ID_PATTERN.matcher(userId).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Login ID must be 3-100 characters: letters, numbers, . _ - @");
        }
        signupService.assertLoginIdAvailable(userId, company.getId());
        String fullName = required(text(body, "fullName"), "Full name");
        String email = email(text(body, "email"), true);

        User user = new User();
        user.setLoginId(userId);
        user.setOrganization(company);
        user.setFullName(fullName);
        user.setName(fullName);
        user.setEmail(email);
        user.setActiveStatus("Y");
        user.setAvailableChecking("N");
        user.setMultiDevices(MultiDevice.OFF);
        user.setJobType(jobTypes.getObject().defaultCode(company.getId()));
        user.setRoles(new HashSet<>(Set.of(Role.USER)));
        user.setDefault_work_hour(companySettings.defaultHourSet(company.getId()));
        applyEditableFields(user, body, true);
        user.setUpdatedBy(hr);
        user.setUpdatedAt(LocalDate.now());
        userRepository.save(user);
        initializeLeaveBalances(user);
        overtimeBalances.ifAvailable(ob -> ob.addToStartedMonths(user)); // join overtime months already started
        assignments.ifAvailable(as -> as.start(user));

        Map<String, Object> result = new LinkedHashMap<>(view(user, Map.of()));
        result.put("login", accountAdminService.createLoginForEmployee(user));
        return result;
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> body) {
        User hr = requireHr();
        User user = findInMyCompany(id);
        if (body.containsKey("fullName")) {
            String n = required(text(body, "fullName"), "Full name");
            user.setFullName(n);
            user.setName(n);
        }
        if (body.containsKey("email")) user.setEmail(email(text(body, "email"), true));
        applyEditableFields(user, body, false);
        user.setUpdatedBy(hr);
        user.setUpdatedAt(LocalDate.now());
        userRepository.save(user);
        accountAdminService.syncAccountProfile(user, null);
        return view(user, accountAdminService.loginStatuses(user.getOrganization().getId()));
    }

    /** Deactivated employees cannot sign in and are hidden from attendance and leave screens. */
    @Transactional
    public Map<String, Object> setActive(Long id, boolean active) {
        User hr = requireHr();
        User user = findInMyCompany(id);
        if (!active && user.getId().equals(hr.getId())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "You cannot deactivate yourself.");
        }
        // the company must keep at least one active HR admin, or nobody could manage it any more
        if (!active && user.getRoles() != null && user.getRoles().contains(com.kosign.bizweb_lms.employee.model.Role.HR_ADMIN)
                && userRepository.findByOrganization_IdOrderByIdDesc(user.getOrganization().getId()).stream()
                .filter(u -> !u.getId().equals(user.getId()) && "Y".equalsIgnoreCase(nvl(u.getActiveStatus(), "Y")))
                .noneMatch(u -> u.getRoles() != null && u.getRoles().contains(com.kosign.bizweb_lms.employee.model.Role.HR_ADMIN))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "This is the company's last HR admin. Make someone else HR admin first.");
        }
        user.setActiveStatus(active ? "Y" : "N");
        user.setUpdatedBy(hr);
        user.setUpdatedAt(LocalDate.now());
        userRepository.save(user);
        accountAdminService.syncAccountProfile(user, null);
        return view(user, accountAdminService.loginStatuses(user.getOrganization().getId()));
    }

    /**
     * HR removes an employee by sign-in id: the same checks as deactivating (not yourself, not the
     * company's last HR admin), then the employee is taken off check-in and their devices are removed.
     */
    @Transactional
    public void removeByLoginId(String loginId) {
        String orgId = requireHr().getOrganization().getId();
        User user = userRepository.findByLoginIdAndOrganization_Id(loginId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
        setActive(user.getId(), false);
        userService.removeUserByUpdateActiveStatus(loginId);
    }

    /** Creates a login (with a temporary password) for an employee that has none. */
    @Transactional
    public Map<String, Object> createLogin(Long id) {
        requireHr();
        User user = findInMyCompany(id);
        if (!"Y".equalsIgnoreCase(nvl(user.getActiveStatus(), "Y"))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Reactivate the employee first.");
        }
        return accountAdminService.createLoginForEmployee(user);
    }

    // ---------------------------------------------------------------- helpers

    private void applyEditableFields(User user, Map<String, Object> body, boolean creating) {
        if (body.containsKey("phone")) user.setPhone(trimToNull(text(body, "phone")));
        if (body.containsKey("position")) user.setPosition(trimToNull(text(body, "position")));
        if (body.containsKey("employeeNo")) user.setInternalId(trimToNull(text(body, "employeeNo")));
        if (body.containsKey("gender")) user.setGender(trimToNull(text(body, "gender")));
        if (body.containsKey("dateOfBirth")) user.setDateOfBirth(trimToNull(text(body, "dateOfBirth")));
        if (body.containsKey("hiredDate")) {
            String d = trimToNull(text(body, "hiredDate"));
            try {
                user.setHiredDate(d == null ? null : LocalDate.parse(d));
            } catch (Exception e) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Hired date must look like 2026-01-31.");
            }
        }
        if (body.containsKey("departmentId") || creating) {
            Object raw = body.get("departmentId");
            if (raw == null || raw.toString().isBlank()) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Department is required.");
            }
            Long deptId;
            try {
                deptId = Long.valueOf(raw.toString());
            } catch (NumberFormatException e) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Unknown department.");
            }
            Department dept = departmentRepository.findById(deptId)
                    .filter(d -> d.getOrganization() != null && d.getOrganization().getId().equals(user.getOrganization().getId()))
                    .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown department."));
            user.setDepartment(dept);
        }
        Object roleId = body.get("roleId");
        if (roleId != null && !roleId.toString().isBlank()) {
            try {
                roleService.assign(user, Long.valueOf(roleId.toString()));
            } catch (NumberFormatException e) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Unknown role.");
            }
        } else if (creating) {
            roleService.ensureDefaultRoles(user.getOrganization().getId());
            roleService.list().stream()
                    .filter(r -> Boolean.TRUE.equals(r.get("system")) && "USER".equals(r.get("baseRole")))
                    .findFirst()
                    .ifPresent(r -> roleService.assign(user, (Long) r.get("id")));
        }
    }

    private Map<String, Object> view(User u, Map<String, String> logins) {
        return view(u, logins, roleService.roleOf(u));
    }

    private Map<String, Object> view(User u, Map<String, String> logins, CompanyRole role) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("userId", u.getLoginId());
        m.put("fullName", nvl(u.getFullName(), u.getName()));
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("position", u.getPosition());
        m.put("employeeNo", u.getInternalId());
        m.put("gender", u.getGender());
        m.put("dateOfBirth", u.getDateOfBirth());
        m.put("hiredDate", u.getHiredDate());
        m.put("profilePhoto", u.getProfilePhoto());
        if (u.getDepartment() != null) {
            m.put("departmentId", u.getDepartment().getId());
            m.put("departmentName", u.getDepartment().getName());
        }
        m.put("roleId", role == null ? null : role.getId());
        m.put("roleName", role == null ? null : role.getName());
        m.put("baseRole", role == null ? null : role.getBaseRole().name());
        m.put("activeStatus", nvl(u.getActiveStatus(), "Y"));
        m.put("loginStatus", u.getLoginId() == null ? "NO_LOGIN"
                : logins.getOrDefault(u.getLoginId().toLowerCase(), "NO_LOGIN"));
        m.put("updatedAt", u.getUpdatedAt());
        return m;
    }

    private User requireHr() {
        User me = userService.getLoggedInUser();
        if (me == null || me.getRoles() == null || !me.getRoles().contains(Role.HR_ADMIN)) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can manage employees.");
        }
        if (me.getOrganization() == null) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Your account has no company.");
        }
        return me;
    }

    private User findInMyCompany(Long id) {
        String orgId = requireHr().getOrganization().getId();
        return userRepository.findById(id)
                .filter(u -> u.getOrganization() != null && u.getOrganization().getId().equals(orgId))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
    }

    private void initializeLeaveBalances(User user) {
        int year = DateUtils.getCurrentYear();
        // same start and expiry as the colleagues' balances, when HR generated the year for a period
        LeaveBalance period = leaveBalanceRepository
                .findFirstByYearAndUser_Organization_IdAndValidUntilNotNull(year, CompanySettings.orgOf(user)).orElse(null);
        for (LeaveType leaveType : companySettings.leaveTypesFor(CompanySettings.orgOf(user))) {
            leaveBalanceRepository.save(LeaveBalance.builder()
                    .user(user)
                    .leaveType(leaveType)
                    .year(year)
                    .validFrom(period == null ? null : period.getValidFrom())
                    .validUntil(period == null ? null : period.getValidUntil())
                    .balanceDay(companySettings.defaultDays(CompanySettings.orgOf(user), leaveType))
                    .build());
        }
    }

    private static String email(String e, boolean required) {
        if (isBlank(e)) {
            if (required) throw new AuthException(HttpStatus.BAD_REQUEST, "Email is required (the temporary password is sent there).");
            return null;
        }
        String v = e.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(v).matches()) throw new AuthException(HttpStatus.BAD_REQUEST, "Email is not valid.");
        return v;
    }

    private static String text(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : v.toString();
    }

    private static boolean contains(String s, String q) {
        return s != null && s.toLowerCase().contains(q);
    }

    private static String required(String v, String label) {
        if (isBlank(v)) throw new AuthException(HttpStatus.BAD_REQUEST, label + " is required.");
        return v.trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private static String nvl(String a, String b) {
        return isBlank(a) ? b : a;
    }
}
