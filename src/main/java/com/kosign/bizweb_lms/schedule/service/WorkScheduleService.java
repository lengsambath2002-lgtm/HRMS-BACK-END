package com.kosign.bizweb_lms.schedule.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Who works which schedule. Schedules themselves (start/end times) are managed by the hour-set
 * endpoints; this assigns them to people. Reading and assigning need "attendance.policy" (or HR).
 */
@Service
@RequiredArgsConstructor
public class WorkScheduleService {

    public static final String PERM = "attendance.policy";

    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final HourSetRepository hourSetRepository;
    private final UserRepository userRepository;

    /** The company's schedules with how many active people work each, and the company default. */
    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        List<User> people = active(orgId);
        Map<Long, Long> counts = new HashMap<>();
        long none = 0;
        for (User u : people) {
            if (u.getDefault_work_hour() == null) none++;
            else counts.merge(u.getDefault_work_hour().getId(), 1L, Long::sum);
        }
        Organization company = currentCompany.organization();
        List<Map<String, Object>> list = new ArrayList<>();
        for (HourSet h : hourSetRepository.findByOrgIdOrderByIdAsc(orgId)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.getId());
            m.put("startWorkTime", h.getStartWorkTime());
            m.put("endWorkTime", h.getEndWorkTime());
            m.put("flexMinutes", h.getFlexMinutes() == null ? 0 : h.getFlexMinutes());
            m.put("workType", h.getWorkHourSet() == null || h.getWorkHourSet().getWorkType() == null ? null : h.getWorkHourSet().getWorkType().name());
            m.put("workHourSetId", h.getWorkHourSet() == null ? null : h.getWorkHourSet().getId());
            m.put("kindName", h.getWorkHourSet() == null ? null : h.getWorkHourSet().getName());
            m.put("people", counts.getOrDefault(h.getId(), 0L));
            m.put("isDefault", Objects.equals(company.getDefaultHourSetId(), h.getId()));
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("schedules", list);
        out.put("withoutSchedule", none);
        out.put("defaultHourSetId", company.getDefaultHourSetId());
        return out;
    }

    /** Active people of the company with their unit and schedule. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> people() {
        roleService.requirePermission(PERM);
        return active(currentCompany.id()).stream()
                .sorted(Comparator.comparing(u -> Optional.ofNullable(u.getFullName()).orElse("")))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", u.getId());
                    m.put("name", Optional.ofNullable(u.getFullName()).orElse(u.getLoginId()));
                    m.put("loginId", u.getLoginId());
                    m.put("photo", u.getProfilePhoto());
                    m.put("position", u.getPosition());
                    m.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
                    m.put("unitCode", u.getDepartment() == null ? null : u.getDepartment().getDepartmentCode());
                    m.put("scheduleId", u.getDefault_work_hour() == null ? null : u.getDefault_work_hour().getId());
                    return m;
                })
                .toList();
    }

    /** Puts the people on the schedule. */
    @Transactional
    public Map<String, Object> assign(Long scheduleId, Collection<?> rawUserIds) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        if (scheduleId == null) throw bad("Choose a schedule.");
        HourSet schedule = hourSetRepository.findByIdAndOrgId(scheduleId, orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Schedule not found."));
        if (rawUserIds == null || rawUserIds.isEmpty()) throw bad("Choose at least one person.");
        if (rawUserIds.size() > 5000) throw bad("Too many people at once.");
        List<User> users = new ArrayList<>();
        for (Object o : rawUserIds) {
            long id;
            try {
                id = Long.parseLong(String.valueOf(o));
            } catch (NumberFormatException e) {
                throw bad("Invalid person id: " + o);
            }
            users.add(currentCompany.ownUser(id)); // 404 for anyone outside the company
        }
        users.forEach(u -> u.setDefault_work_hour(schedule));
        userRepository.saveAll(users);
        return Map.of("updated", users.size());
    }

    private List<User> active(String orgId) {
        return userRepository.findByOrganization_Id(orgId).stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .toList();
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
