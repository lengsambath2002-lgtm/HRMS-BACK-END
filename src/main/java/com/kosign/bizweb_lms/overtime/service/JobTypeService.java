package com.kosign.bizweb_lms.overtime.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.overtime.model.CompanyJobType;
import com.kosign.bizweb_lms.overtime.repository.CompanyJobTypeRepository;
import com.kosign.bizweb_lms.overtime.repository.OvertimeBalanceRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Each company's job types and their overtime rules (monthly limit, weekend/holiday maximum).
 * Replaces the fixed SW / NON_SW rules; a company starts with those two and can change, add or remove types.
 */
@Service
@RequiredArgsConstructor
public class JobTypeService {

    public static final String PERM = "overtime.policy";

    private final CompanyJobTypeRepository repository;
    private final UserRepository userRepository;
    private final OvertimeBalanceRepository overtimeBalanceRepository;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    // ------------------------------------------------------------------ lookups used by overtime rules

    /** The company's job types, creating the two standard ones the first time. */
    @Transactional(propagation = Propagation.REQUIRED)
    public List<CompanyJobType> types(String orgId) {
        List<CompanyJobType> list = repository.findByOrgIdOrderBySortOrderAscIdAsc(orgId);
        if (!list.isEmpty() || orgId == null) return list;
        repository.save(seed(orgId, "SW", "Software engineer", 40.0, 6, false, 1));
        repository.save(seed(orgId, "NON_SW", "Non-software staff", 12.0, 5, true, 2));
        return repository.findByOrgIdOrderBySortOrderAscIdAsc(orgId);
    }

    /** The type a code means in the company; unknown or empty codes fall back to the company default. */
    @Transactional
    public CompanyJobType resolve(String orgId, String code) {
        return pick(types(orgId), code);
    }

    /** The type with this code from an already loaded list, else the default type. */
    private CompanyJobType pick(List<CompanyJobType> list, String code) {
        if (list.isEmpty()) return fallback();
        if (code != null) {
            for (CompanyJobType t : list) if (t.getCode().equals(code)) return t;
        }
        return list.stream().filter(CompanyJobType::isDefaultType).findFirst().orElse(list.get(0));
    }

    @Transactional
    public CompanyJobType of(User user) {
        String orgId = user.getOrganization() == null ? null : user.getOrganization().getId();
        return resolve(orgId, user.getJobType());
    }

    /** Code new employees of the company get. */
    @Transactional
    public String defaultCode(String orgId) {
        return resolve(orgId, null).getCode();
    }

    // ------------------------------------------------------------------ management (Overtime operations)

    @Transactional
    public List<Map<String, Object>> list() {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        List<CompanyJobType> list = types(orgId);
        String def = pick(list, null).getCode();
        // the types are loaded once above; resolving per employee from the database ran a query per person
        Map<String, Long> people = currentCompany.ownUsers().stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .collect(Collectors.groupingBy(u -> pick(list, u.getJobType()).getCode(), Collectors.counting()));
        return list.stream().map(t -> view(t, people.getOrDefault(t.getCode(), 0L), def)).toList();
    }

    @Transactional
    public List<Map<String, Object>> save(Long id, Map<String, Object> body) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        List<CompanyJobType> existing = types(orgId);
        CompanyJobType t = id == null ? new CompanyJobType()
                : repository.findByIdAndOrgId(id, orgId).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Job type not found."));
        String name = str(body.get("name"));
        if (name == null || name.length() > 80) throw bad("Give the job type a name (up to 80 characters).");
        if (existing.stream().anyMatch(x -> !Objects.equals(x.getId(), t.getId()) && x.getName().equalsIgnoreCase(name)))
            throw bad("There is already a job type called " + name + ".");
        Double limit = num(body.get("monthlyLimitHours"));
        if (limit == null || limit < 0 || limit > 300) throw bad("Monthly limit must be between 0 and 300 hours.");
        Double weekend = num(body.get("weekendMaxHours"));
        if (weekend == null || weekend < 0 || weekend > 10)
            throw bad("Weekend and holiday maximum must be between 0 and 10 hours (Cambodian Labour Law: at most 10 working hours a day).");

        boolean limitChanged = t.getMonthlyLimitHours() != null && !t.getMonthlyLimitHours().equals(limit);
        if (id == null) {
            t.setOrgId(orgId);
            t.setCode("JT_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
            t.setSortOrder(existing.size() + 1);
        }
        t.setName(name);
        t.setMonthlyLimitHours(limit);
        t.setWeekendMaxHours((int) Math.round(weekend));
        repository.save(t);
        if (Boolean.TRUE.equals(body.get("isDefault"))) makeDefault(orgId, t);

        // A new limit applies to this month and later months already started, for people of this type.
        if (limitChanged && Boolean.TRUE.equals(body.get("applyToCurrent"))) {
            LocalDate now = LocalDate.now();
            currentCompany.ownUsers().stream()
                    .filter(u -> t.getCode().equals(resolve(orgId, u.getJobType()).getCode()))
                    .flatMap(u -> overtimeBalanceRepository.findByUserAndYear(u, now.getYear()).stream())
                    .filter(b -> b.getMonth() >= now.getMonthValue())
                    .forEach(b -> { b.setMonthlyLimitHours(limit); overtimeBalanceRepository.save(b); });
        }
        return list();
    }

    @Transactional
    public List<Map<String, Object>> setDefault(Long id) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        types(orgId);
        CompanyJobType t = repository.findByIdAndOrgId(id, orgId).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Job type not found."));
        makeDefault(orgId, t);
        return list();
    }

    @Transactional
    public List<Map<String, Object>> delete(Long id) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        List<CompanyJobType> all = types(orgId);
        CompanyJobType t = repository.findByIdAndOrgId(id, orgId).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Job type not found."));
        if (all.size() <= 1) throw bad("Keep at least one job type.");
        if (t.isDefaultType()) throw bad("This is the type new employees get. Choose another default first.");
        long people = currentCompany.ownUsers().stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .filter(u -> t.getCode().equals(resolve(orgId, u.getJobType()).getCode()))
                .count();
        if (people > 0) throw bad(people + (people == 1 ? " person has" : " people have") + " this job type. Move them to another type first.");
        repository.delete(t);
        return list();
    }

    /** Put people on a job type: { code, userIds }. Their current and future overtime months follow the type's limit. */
    @Transactional
    public Map<String, Object> assign(String code, Collection<?> userIds) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        CompanyJobType t = repository.findByOrgIdAndCode(orgId, code == null ? "" : code)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Job type not found."));
        if (userIds == null || userIds.isEmpty()) throw bad("Choose at least one person.");
        LocalDate now = LocalDate.now();
        int n = 0;
        for (Object o : userIds) {
            User u = currentCompany.ownUser(Long.valueOf(String.valueOf(o)));
            u.setJobType(t.getCode());
            userRepository.save(u);
            overtimeBalanceRepository.findByUserAndYear(u, now.getYear()).stream()
                    .filter(b -> b.getMonth() >= now.getMonthValue())
                    .forEach(b -> { b.setJobType(t.getCode()); b.setMonthlyLimitHours(t.getMonthlyLimitHours()); overtimeBalanceRepository.save(b); });
            n++;
        }
        return Map.of("updated", n);
    }

    /** Everyone with their job type (for the Job types tab). */
    @Transactional
    public List<Map<String, Object>> people() {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        return currentCompany.ownUsers().stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .sorted(Comparator.comparing(u -> Optional.ofNullable(u.getFullName()).orElse(u.getLoginId())))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", u.getId());
                    m.put("name", Optional.ofNullable(u.getFullName()).orElse(u.getLoginId()));
                    m.put("loginId", u.getLoginId());
                    m.put("photo", u.getProfilePhoto());
                    m.put("position", u.getPosition());
                    m.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
                    m.put("unitCode", u.getDepartment() == null ? null : u.getDepartment().getDepartmentCode());
                    m.put("jobType", resolve(orgId, u.getJobType()).getCode());
                    return m;
                }).toList();
    }

    // ------------------------------------------------------------------ helpers

    private void makeDefault(String orgId, CompanyJobType chosen) {
        for (CompanyJobType x : repository.findByOrgIdOrderBySortOrderAscIdAsc(orgId)) {
            boolean d = x.getId().equals(chosen.getId());
            if (x.isDefaultType() != d) {
                x.setDefaultType(d);
                repository.save(x);
            }
        }
    }

    private Map<String, Object> view(CompanyJobType t, long people, String def) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("code", t.getCode());
        m.put("name", t.getName());
        m.put("monthlyLimitHours", t.getMonthlyLimitHours());
        m.put("weekendMaxHours", t.getWeekendMaxHours());
        m.put("isDefault", t.getCode().equals(def));
        m.put("people", people);
        return m;
    }

    private static CompanyJobType seed(String orgId, String code, String name, double limit, int weekend, boolean def, int order) {
        CompanyJobType t = new CompanyJobType();
        t.setOrgId(orgId);
        t.setCode(code);
        t.setName(name);
        t.setMonthlyLimitHours(limit);
        t.setWeekendMaxHours(weekend);
        t.setDefaultType(def);
        t.setSortOrder(order);
        return t;
    }

    /** Only for users without a company (should not happen): the old non-software rules. */
    private static CompanyJobType fallback() {
        return seed(null, "NON_SW", "Staff", 12.0, 5, true, 0);
    }

    private static String str(Object o) {
        if (o == null) return null;
        String s = o.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Double num(Object o) {
        if (o == null || "".equals(o)) return null;
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.valueOf(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
