package com.lsb.hrms.employee.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.model.CompanyRole;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.repository.CompanyRoleRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Company-defined roles. Each company manages its own list; built-in roles are created for every
 * company. A user's built-in access level ({@code users.roles}) always follows their role's
 * {@code baseRole}, so existing permission checks in the backend keep working.
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    /** Management areas a role can be given, in menu order. key -> label. */
    public static final Map<String, String> PERMISSIONS;

    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("leave.manage", "Manage leave requests");
        p.put("overtime.manage", "Manage overtime requests");
        p.put("attendance.manage", "Manage attendance");
        p.put("leave.policy", "Leave operations (balances & entitlements)");
        p.put("overtime.policy", "Overtime operations (balances & working days)");
        p.put("attendance.policy", "Attendance operations (schedules, locations, check-in methods)");
        p.put("employees.manage", "Employee management");
        p.put("users.manage", "User management (sign-ups, logins, locks)");
        p.put("departments.manage", "Organization structure (units, heads)");
        p.put("jobs.manage", "Job levels, career grades & positions");
        p.put("workflows.manage", "Approval workflows & delegations");
        p.put("roles.manage", "Roles & permissions");
        p.put("holidays.manage", "Holidays & company events (calendar)");
        p.put("policies.manage", "Company policies (write & publish)");
        p.put("board.manage", "Board (add and set up boards, write, pin & hide posts, see who read them)");
        p.put("settings.manage", "Company settings (profile, sign-in)");
        PERMISSIONS = Collections.unmodifiableMap(p);
    }

    private static final Set<String> MANAGER_DEFAULT = Set.of("leave.manage", "overtime.manage", "attendance.manage");

    private final CompanyRoleRepository roleRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final UserService userService;
    private final com.lsb.hrms.auth.repository.AuthAccountRepository accountRepository;

    // ------------------------------------------------------------------ read

    public List<Map<String, String>> permissionCatalog() {
        List<Map<String, String>> list = new ArrayList<>();
        PERMISSIONS.forEach((k, v) -> list.add(Map.of("key", k, "label", v)));
        return list;
    }

    @Transactional
    public List<Map<String, Object>> list() {
        String orgId = myOrgId();
        ensureDefaultRoles(orgId);
        Map<Long, Long> counts = new HashMap<>();
        var roleOfUser = resolver(orgId);
        for (User u : userRepository.findByOrganization_IdOrderByIdDesc(orgId)) {
            CompanyRole role = roleOfUser.apply(u);
            Long rid = role == null ? null : role.getId();
            if (rid != null) counts.merge(rid, 1L, Long::sum);
        }
        return roleRepository.findByOrgIdOrderBySystemDescIdAsc(orgId).stream()
                .map(r -> view(r, counts.getOrDefault(r.getId(), 0L)))
                .toList();
    }

    /** Permissions of the signed-in user (drives which menus they see). */
    @Transactional
    public Map<String, Object> myAccess() {
        User me = userService.getLoggedInUser();
        Map<String, Object> m = new LinkedHashMap<>();
        if (me == null || me.getOrganization() == null) {
            m.put("permissions", List.of());
            return m;
        }
        ensureDefaultRoles(me.getOrganization().getId());
        CompanyRole role = roleOf(me);
        m.put("roleId", role == null ? null : role.getId());
        m.put("roleName", role == null ? null : role.getName());
        m.put("baseRole", role == null ? null : role.getBaseRole().name());
        // HR admins may do everything (same rule as requirePermission), including permissions added after their role was saved.
        boolean hr = me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN);
        m.put("permissions", hr ? new ArrayList<>(PERMISSIONS.keySet())
                : role == null ? List.of() : known(role.getPermissions()));
        m.put("dataScope", role == null ? "SELF" : role.effectiveScope().name());
        m.put("platformAdmin", accountRepository.findByUserIdAndOrgId(me.getLoginId(), me.getOrganization().getId())
                .map(a -> a.isPlatformAdmin()).orElse(false));
        return m;
    }

    // ----------------------------------------------------------------- write

    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        String orgId = requireRoleManager().getOrganization().getId();
        ensureDefaultRoles(orgId);
        CompanyRole role = new CompanyRole();
        role.setOrgId(orgId);
        role.setSystem(false);
        apply(role, body, true);
        roleRepository.save(role);
        return view(role, 0);
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> body) {
        requireRoleManager();
        CompanyRole role = findInMyCompany(id);
        if (role.isSystem() && role.getBaseRole() == Role.HR_ADMIN) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The built-in HR Admin role always has every permission and cannot be changed.");
        }
        Role before = role.getBaseRole();
        apply(role, body, false);
        roleRepository.save(role);
        if (before != role.getBaseRole()) {
            for (User u : usersWithRole(role)) {
                u.setRoles(new HashSet<>(Set.of(role.getBaseRole())));
                userRepository.save(u);
            }
        }
        return view(role, usersWithRole(role).size());
    }

    @Transactional
    public void delete(Long id) {
        requireRoleManager();
        CompanyRole role = findInMyCompany(id);
        if (role.isSystem()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Built-in roles cannot be deleted.");
        }
        int members = usersWithRole(role).size();
        if (members > 0) {
            throw new AuthException(HttpStatus.BAD_REQUEST,
                    "Give the " + members + " employee(s) with \"" + role.getName() + "\" another role first.");
        }
        roleRepository.delete(role);
    }

    /** Assigns a company role to an employee and mirrors its base level into users.roles. */
    @Transactional
    public void assign(User user, Long roleId) {
        CompanyRole role = roleRepository.findById(roleId)
                .filter(r -> user.getOrganization() != null && r.getOrgId().equals(user.getOrganization().getId()))
                .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "Unknown role."));
        boolean wasHr = user.getRoles() != null && user.getRoles().contains(Role.HR_ADMIN);
        if (wasHr && role.getBaseRole() != Role.HR_ADMIN && user.getId() != null) {
            long otherHr = userRepository.findByOrganization_IdOrderByIdDesc(user.getOrganization().getId()).stream()
                    .filter(u -> !u.getId().equals(user.getId()))
                    .filter(u -> "Y".equalsIgnoreCase(u.getActiveStatus() == null ? "Y" : u.getActiveStatus()))
                    .filter(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                    .count();
            if (otherHr == 0) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "The company needs at least one HR admin.");
            }
        }
        user.setCompanyRoleId(role.getId());
        user.setRoles(new HashSet<>(Set.of(role.getBaseRole())));
    }

    /** Role shown for a user: their company role, or the built-in role matching their access level. */
    @Transactional
    public CompanyRole roleOf(User user) {
        if (user.getOrganization() == null) return null;
        if (user.getCompanyRoleId() != null) {
            Optional<CompanyRole> r = roleRepository.findById(user.getCompanyRoleId());
            if (r.isPresent()) return r.get();
        }
        ensureDefaultRoles(user.getOrganization().getId());
        return roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(user.getOrganization().getId(), baseOf(user)).orElse(null);
    }

    /**
     * roleOf for many users of one company: loads the company's roles once instead of one or two queries per
     * user (lists of 100+ employees ran hundreds of queries).
     */
    @Transactional
    public java.util.function.Function<User, CompanyRole> resolver(String orgId) {
        ensureDefaultRoles(orgId);
        List<CompanyRole> all = roleRepository.findByOrgIdOrderBySystemDescIdAsc(orgId);
        Map<Long, CompanyRole> byId = new HashMap<>();
        Map<Role, CompanyRole> systemByBase = new HashMap<>();
        for (CompanyRole r : all) {
            byId.put(r.getId(), r);
            if (r.isSystem() && r.getBaseRole() != null) {
                CompanyRole first = systemByBase.get(r.getBaseRole());
                if (first == null || r.getId() < first.getId()) systemByBase.put(r.getBaseRole(), r);
            }
        }
        return user -> {
            if (user.getOrganization() == null) return null;
            if (!orgId.equals(user.getOrganization().getId())) return roleOf(user);
            if (user.getCompanyRoleId() != null) {
                CompanyRole r = byId.get(user.getCompanyRoleId());
                if (r != null) return r;
                Optional<CompanyRole> other = roleRepository.findById(user.getCompanyRoleId());
                if (other.isPresent()) return other.get();
            }
            return systemByBase.get(baseOf(user));
        };
    }

    /** Creates the four built-in roles for a company that has none. */
    @Transactional
    public void ensureDefaultRoles(String orgId) {
        if (roleRepository.existsByOrgId(orgId)) return;
        system(orgId, "Employee", "Regular employee: own attendance, leave and overtime.", Role.USER, Set.of());
        system(orgId, "Manager", "Approves the leave and overtime of their team.", Role.MANAGER_ADMIN, MANAGER_DEFAULT);
        system(orgId, "HR Admin", "Full access to the company's HR.", Role.HR_ADMIN, PERMISSIONS.keySet());
        system(orgId, "CEO", "Company leadership.", Role.CEO, MANAGER_DEFAULT);
    }

    /**
     * Adds the organization roles of the enterprise model (Group Admin ... Team Leader) to a company
     * that does not have them yet. They are ordinary roles: the company may edit or delete them.
     */
    @Transactional
    public int ensureOrganizationRoles(String orgId) {
        ensureDefaultRoles(orgId);
        Set<String> all = PERMISSIONS.keySet();
        Set<String> hr = new LinkedHashSet<>(all);
        hr.remove("roles.manage");
        Object[][] specs = {
                {"Group Admin", "Runs the whole group and all its companies.", Role.HR_ADMIN, all, CompanyRole.DataScope.COMPANY},
                {"Company Admin", "Administers this company.", Role.HR_ADMIN, all, CompanyRole.DataScope.COMPANY},
                {"Branch Admin", "Administers one branch and everything under it.", Role.MANAGER_ADMIN,
                        Set.of("leave.manage", "overtime.manage", "attendance.manage", "employees.manage", "departments.manage"),
                        CompanyRole.DataScope.UNIT_TREE},
                {"HR Manager", "Runs HR: employees, leave, organization, jobs.", Role.MANAGER_ADMIN, hr, CompanyRole.DataScope.COMPANY},
                {"Department Manager", "Heads a department and approves its requests.", Role.MANAGER_ADMIN,
                        MANAGER_DEFAULT, CompanyRole.DataScope.UNIT_TREE},
                {"Team Leader", "Leads a team and approves its requests.", Role.MANAGER_ADMIN,
                        MANAGER_DEFAULT, CompanyRole.DataScope.OWN_UNIT},
        };
        int n = 0;
        for (Object[] r : specs) {
            if (roleRepository.existsByOrgIdAndNameIgnoreCase(orgId, (String) r[0])) continue;
            CompanyRole role = new CompanyRole();
            role.setOrgId(orgId);
            role.setName((String) r[0]);
            role.setDescription((String) r[1]);
            role.setBaseRole((Role) r[2]);
            @SuppressWarnings("unchecked") Set<String> perms = (Set<String>) r[3];
            role.setPermissions(new LinkedHashSet<>(PERMISSIONS.keySet().stream().filter(perms::contains).toList()));
            role.setDataScope((CompanyRole.DataScope) r[4]);
            role.setSystem(false);
            roleRepository.save(role);
            n++;
        }
        return n;
    }

    @Transactional
    public int ensureDefaultRolesForAllCompanies() {
        int n = 0;
        for (Organization o : organizationRepository.findAll()) {
            if (!roleRepository.existsByOrgId(o.getId())) {
                ensureDefaultRoles(o.getId());
                n++;
            }
        }
        return n;
    }

    // --------------------------------------------------------------- helpers

    private void apply(CompanyRole role, Map<String, Object> body, boolean creating) {
        Object rawName = body.get("name");
        if (creating || rawName != null) {
            String name = rawName == null ? "" : rawName.toString().trim();
            if (name.isEmpty()) throw new AuthException(HttpStatus.BAD_REQUEST, "Role name is required.");
            if (name.length() > 60) throw new AuthException(HttpStatus.BAD_REQUEST, "Role name is too long.");
            if (!name.equalsIgnoreCase(role.getName() == null ? "" : role.getName())
                    && roleRepository.existsByOrgIdAndNameIgnoreCase(role.getOrgId(), name)) {
                throw new AuthException(HttpStatus.CONFLICT, "A role named \"" + name + "\" already exists.");
            }
            if (role.isSystem() && !name.equals(role.getName())) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Built-in roles cannot be renamed.");
            }
            role.setName(name);
        }
        if (body.containsKey("description")) {
            Object d = body.get("description");
            String desc = d == null ? null : d.toString().trim();
            role.setDescription(desc == null || desc.isEmpty() ? null : desc.substring(0, Math.min(300, desc.length())));
        }
        Object rawBase = body.get("baseRole");
        if (creating || rawBase != null) {
            if (role.isSystem() && rawBase != null && !rawBase.toString().equalsIgnoreCase(role.getBaseRole().name())) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "The access level of a built-in role cannot be changed.");
            }
            try {
                role.setBaseRole(Role.valueOf(rawBase == null ? "USER" : rawBase.toString().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new AuthException(HttpStatus.BAD_REQUEST, "Access level must be USER, MANAGER_ADMIN, HR_ADMIN or CEO.");
            }
        }
        if (body.containsKey("dataScope")) {
            Object sc = body.get("dataScope");
            if (sc == null || sc.toString().isBlank()) {
                role.setDataScope(null);
            } else {
                try {
                    role.setDataScope(CompanyRole.DataScope.valueOf(sc.toString().trim().toUpperCase()));
                } catch (IllegalArgumentException e) {
                    throw new AuthException(HttpStatus.BAD_REQUEST, "Scope must be COMPANY, UNIT_TREE, OWN_UNIT or SELF.");
                }
            }
            if (role.getBaseRole() == Role.HR_ADMIN && role.isSystem()) role.setDataScope(CompanyRole.DataScope.COMPANY);
        }
        Object rawPerms = body.get("permissions");
        if (rawPerms instanceof Collection<?> c) {
            role.setPermissions(permissionsToSave(c));
        } else if (creating) {
            role.setPermissions(new LinkedHashSet<>());
        }
    }

    /** Permissions that were removed from the product; skipped when a role is saved or read. */
    static final Set<String> LEGACY_PERMISSIONS = Set.of("devices.manage");

    /**
     * Permissions of a role being saved. Permissions removed from the product (still stored on old
     * roles and echoed back by the role editor) are dropped, so such a role can still be edited;
     * any other unknown key is refused (400).
     */
    static Set<String> permissionsToSave(Collection<?> requested) {
        Set<String> perms = new LinkedHashSet<>();
        for (Object o : requested) {
            String k = String.valueOf(o);
            if (LEGACY_PERMISSIONS.contains(k)) continue;
            if (!PERMISSIONS.containsKey(k)) throw new AuthException(HttpStatus.BAD_REQUEST, "Unknown permission: " + k);
            perms.add(k);
        }
        return perms;
    }

    /** Stored permissions that still exist; old ones left in the database are skipped. */
    private static List<String> known(Collection<String> perms) {
        if (perms == null) return new ArrayList<>();
        return new ArrayList<>(perms.stream().filter(PERMISSIONS::containsKey).toList());
    }

    private void system(String orgId, String name, String description, Role base, Set<String> perms) {
        CompanyRole r = new CompanyRole();
        r.setOrgId(orgId);
        r.setName(name);
        r.setDescription(description);
        r.setBaseRole(base);
        r.setSystem(true);
        r.setPermissions(new LinkedHashSet<>(PERMISSIONS.keySet().stream().filter(perms::contains).toList()));
        roleRepository.save(r);
    }

    private Map<String, Object> view(CompanyRole r, long members) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("name", r.getName());
        m.put("description", r.getDescription());
        m.put("baseRole", r.getBaseRole().name());
        m.put("permissions", known(r.getPermissions()));
        m.put("system", r.isSystem());
        m.put("dataScope", r.getDataScope() == null ? null : r.getDataScope().name());
        m.put("effectiveScope", r.effectiveScope().name());
        m.put("members", members);
        return m;
    }

    private List<User> usersWithRole(CompanyRole role) {
        var roleOfUser = resolver(role.getOrgId());
        return userRepository.findByOrganization_IdOrderByIdDesc(role.getOrgId()).stream()
                .filter(u -> { CompanyRole r = roleOfUser.apply(u); return r != null && role.getId().equals(r.getId()); })
                .toList();
    }

    /** Company role id of a user, falling back to the built-in role of their access level. */
    private Long effectiveRoleId(User u) {
        if (u.getCompanyRoleId() != null) return u.getCompanyRoleId();
        if (u.getOrganization() == null) return null;
        return roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(u.getOrganization().getId(), baseOf(u))
                .map(CompanyRole::getId).orElse(null);
    }

    private static Role baseOf(User u) {
        Set<Role> roles = u.getRoles() == null ? Set.of() : u.getRoles();
        if (roles.contains(Role.HR_ADMIN)) return Role.HR_ADMIN;
        if (roles.contains(Role.CEO)) return Role.CEO;
        if (roles.contains(Role.MANAGER_ADMIN)) return Role.MANAGER_ADMIN;
        return Role.USER;
    }

    private CompanyRole findInMyCompany(Long id) {
        String orgId = myOrgId();
        return roleRepository.findById(id)
                .filter(r -> r.getOrgId().equals(orgId))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Role not found."));
    }

    private String myOrgId() {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        return me.getOrganization().getId();
    }

    /**
     * The signed-in user when they are an HR admin or their company role has this permission
     * (e.g. "leave.policy"); otherwise 403.
     */
    @Transactional
    public User requirePermission(String permission) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        boolean hr = me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN);
        CompanyRole r = roleOf(me);
        if (!hr && (r == null || r.getPermissions() == null || !r.getPermissions().contains(permission))) {
            throw new AuthException(HttpStatus.FORBIDDEN, "You do not have permission to do this.");
        }
        return me;
    }

    // ───────────── company admins (HR admins) ─────────────

    private User requireHrAdmin() {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        if (me.getRoles() == null || !me.getRoles().contains(Role.HR_ADMIN))
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can manage admins.");
        return me;
    }

    private static boolean active(User u) {
        return "Y".equalsIgnoreCase(u.getActiveStatus() == null ? "Y" : u.getActiveStatus());
    }

    private static Map<String, Object> person(User u, Long meId) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("loginId", u.getLoginId());
        m.put("name", u.getFullName() != null ? u.getFullName() : u.getName());
        m.put("email", u.getEmail());
        m.put("position", u.getPosition());
        m.put("department", u.getDepartment() != null ? u.getDepartment().getName() : null);
        m.put("profilePhoto", u.getProfilePhoto());
        m.put("you", u.getId().equals(meId));
        return m;
    }

    /** The company's HR admins (full access), active ones only. */
    @Transactional
    public List<Map<String, Object>> admins() {
        return adminsOf(requireHrAdmin());
    }

    private List<Map<String, Object>> adminsOf(User me) {
        return userRepository.findByOrganization_IdOrderByIdDesc(me.getOrganization().getId()).stream()
                .filter(RoleService::active)
                .filter(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                .sorted(Comparator.comparing(u -> String.valueOf(u.getFullName() != null ? u.getFullName() : u.getName())))
                .map(u -> person(u, me.getId()))
                .toList();
    }

    /** Makes an active employee of the company an HR admin (the built-in HR admin role). */
    @Transactional
    public List<Map<String, Object>> addAdmin(String loginId) {
        User me = requireHrAdmin();
        String org = me.getOrganization().getId();
        User u = userRepository.findByLoginIdAndOrganization_Id(loginId, org)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
        if (!active(u)) throw new AuthException(HttpStatus.BAD_REQUEST, "This employee is not active.");
        if (u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
            throw new AuthException(HttpStatus.CONFLICT, "Already an admin.");
        ensureDefaultRoles(org);
        CompanyRole hr = roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(org, Role.HR_ADMIN)
                .orElseThrow(() -> new AuthException(HttpStatus.INTERNAL_SERVER_ERROR, "The HR admin role is missing."));
        assign(u, hr.getId());
        u.setUpdatedBy(me);
        u.setUpdatedAt(java.time.LocalDate.now());
        userRepository.save(u);
        return adminsOf(me);
    }

    /** Takes admin rights away (back to the built-in employee role). The company always keeps one HR admin. */
    @Transactional
    public List<Map<String, Object>> removeAdmin(String loginId) {
        User me = requireHrAdmin();
        String org = me.getOrganization().getId();
        User u = userRepository.findByLoginIdAndOrganization_Id(loginId, org)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
        if (u.getRoles() == null || !u.getRoles().contains(Role.HR_ADMIN))
            throw new AuthException(HttpStatus.CONFLICT, "This employee is not an admin.");
        ensureDefaultRoles(org);
        CompanyRole employee = roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(org, Role.USER)
                .orElseThrow(() -> new AuthException(HttpStatus.INTERNAL_SERVER_ERROR, "The employee role is missing."));
        assign(u, employee.getId()); // refuses to remove the last HR admin
        u.setUpdatedBy(me);
        u.setUpdatedAt(java.time.LocalDate.now());
        userRepository.save(u);
        return adminsOf(me);
    }

    /**
     * Permissions of a user's company role, for the request filter (no signed-in user is needed).
     * Null when the user or their company role does not exist.
     */
    @Transactional
    public Set<String> permissionsOf(String loginId, String orgId) {
        if (loginId == null || orgId == null) return null;
        return userRepository.findByLoginIdAndOrganization_Id(loginId, orgId)
                .map(this::roleOf)
                .map(r -> r.getPermissions() == null ? Set.<String>of() : Set.copyOf(r.getPermissions()))
                .orElse(null);
    }

    /** Whether the signed-in user is an HR admin or has this permission (no error when not). */
    @Transactional
    public boolean has(String permission) {
        try {
            requirePermission(permission);
            return true;
        } catch (AuthException e) {
            return false;
        }
    }

    /** Like requirePermission, but any one of the permissions is enough. */
    @Transactional
    public User requireAnyPermission(String... permissions) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        boolean hr = me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN);
        CompanyRole r = roleOf(me);
        boolean any = r != null && r.getPermissions() != null && java.util.Arrays.stream(permissions).anyMatch(r.getPermissions()::contains);
        if (!hr && !any) throw new AuthException(HttpStatus.FORBIDDEN, "You do not have permission to do this.");
        return me;
    }

    /** The signed-in user themselves (by user ID or login ID), or anyone with one of the permissions. */
    @Transactional
    public User requireSelfOrAnyPermission(Long userId, String loginId, String... permissions) {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        if ((userId != null && userId.equals(me.getId())) || (loginId != null && loginId.equalsIgnoreCase(me.getLoginId()))) return me;
        return requireAnyPermission(permissions);
    }

    /**
     * Changing base roles: "roles.manage" is needed, and only an HR admin may give or take away the HR admin role,
     * so nobody can raise themselves to HR admin with a custom role.
     */
    @Transactional
    public User requireCanSetBaseRoles(Collection<String> loginIds, Collection<Role> roles) {
        User me = requireAnyPermission("roles.manage");
        boolean meHr = me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN);
        if (meHr) return me;
        boolean touchesHr = roles != null && roles.contains(Role.HR_ADMIN);
        if (!touchesHr && loginIds != null) {
            touchesHr = userRepository.findAllByLoginIdInAndOrganization_Id(new ArrayList<>(loginIds), me.getOrganization().getId())
                    .stream().anyMatch(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN));
        }
        if (touchesHr) throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can give or remove the HR admin role.");
        return me;
    }

    /** HR admins, or anyone whose role has the "roles.manage" permission. */
    private User requireRoleManager() {
        User me = userService.getLoggedInUser();
        if (me == null || me.getOrganization() == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        boolean hr = me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN);
        CompanyRole r = roleOf(me);
        if (!hr && (r == null || !r.getPermissions().contains("roles.manage"))) {
            throw new AuthException(HttpStatus.FORBIDDEN, "You do not have permission to manage roles.");
        }
        return me;
    }
}
