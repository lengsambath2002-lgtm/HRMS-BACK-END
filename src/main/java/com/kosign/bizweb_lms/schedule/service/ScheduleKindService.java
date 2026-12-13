package com.kosign.bizweb_lms.schedule.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.schedule.model.WorkHourSet;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;
import com.kosign.bizweb_lms.schedule.repository.WorkHourSetRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Kinds of work schedule a company names itself ("Morning shift", "Night shift", "Weekend staff").
 * Each kind is based on full time or part time; the base decides leave days (part time gets half) and checks.
 */
@Service
@RequiredArgsConstructor
public class ScheduleKindService {

    private final WorkHourSetRepository kinds;
    private final HourSetRepository schedules;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    @Transactional
    public List<Map<String, Object>> list() {
        String orgId = currentCompany.id();
        ensureBasics(orgId);
        List<HourSet> all = schedules.findByOrgIdOrderByIdAsc(orgId);
        return kinds.findByOrgIdOrderByIdAsc(orgId).stream().map(k -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", k.getId());
            m.put("name", k.getName());
            m.put("basis", k.getWorkType() == null ? null : k.getWorkType().name());
            m.put("schedules", all.stream().filter(h -> h.getWorkHourSet() != null && k.getId().equals(h.getWorkHourSet().getId())).count());
            return m;
        }).toList();
    }

    @Transactional
    public List<Map<String, Object>> save(Long id, Map<String, Object> body) {
        roleService.requireAnyPermission("attendance.policy", "settings.manage");
        String orgId = currentCompany.id();
        WorkHourSet k = id == null ? new WorkHourSet()
                : kinds.findByIdAndOrgId(id, orgId).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Kind not found."));
        String name = body.get("name") == null ? "" : body.get("name").toString().trim();
        if (name.isEmpty() || name.length() > 80) throw bad("Give the kind a name (up to 80 characters).");
        boolean taken = kinds.findByOrgIdOrderByIdAsc(orgId).stream()
                .anyMatch(x -> !Objects.equals(x.getId(), k.getId()) && name.equalsIgnoreCase(label(x)));
        if (taken) throw bad("There is already a kind called " + name + ".");
        WorkType basis;
        try {
            basis = WorkType.valueOf(String.valueOf(body.getOrDefault("basis", "FULL_TIME")));
        } catch (IllegalArgumentException e) {
            throw bad("Base must be FULL_TIME, PART_TIME or FLEXIBLE.");
        }
        k.setOrgId(orgId);
        k.setName(name);
        k.setWorkType(basis);
        kinds.save(k);
        return list();
    }

    @Transactional
    public List<Map<String, Object>> delete(Long id) {
        roleService.requireAnyPermission("attendance.policy", "settings.manage");
        String orgId = currentCompany.id();
        WorkHourSet k = kinds.findByIdAndOrgId(id, orgId).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Kind not found."));
        long used = schedules.findByOrgIdOrderByIdAsc(orgId).stream()
                .filter(h -> h.getWorkHourSet() != null && id.equals(h.getWorkHourSet().getId())).count();
        if (used > 0) throw bad(used + (used == 1 ? " schedule is" : " schedules are") + " this kind. Change them to another kind first.");
        kinds.delete(k);
        return list();
    }

    /** Every company can pick Full time, Part time and Flexible without setting them up first. */
    private void ensureBasics(String orgId) {
        for (WorkType t : WorkType.values()) {
            if (kinds.findFirstByOrgIdAndWorkTypeOrderByIdAsc(orgId, t).isEmpty()) {
                WorkHourSet k = new WorkHourSet();
                k.setOrgId(orgId);
                k.setWorkType(t);
                kinds.save(k);
            }
        }
    }

    private static String label(WorkHourSet k) {
        if (k.getName() != null && !k.getName().isBlank()) return k.getName();
        return switch (k.getWorkType() == null ? WorkType.FULL_TIME : k.getWorkType()) {
            case PART_TIME -> "Part time";
            case FLEXIBLE -> "Flexible";
            default -> "Full time";
        };
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
