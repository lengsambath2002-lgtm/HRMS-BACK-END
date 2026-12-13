package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.JobPosition;
import com.kosign.bizweb_lms.org.model.OrgUnitType;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.org.repository.EmployeeAssignmentRepository;
import com.kosign.bizweb_lms.org.repository.JobPositionRepository;
import com.kosign.bizweb_lms.org.repository.OrgChangeLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/** Who reports to whom (level-1 approvers), and the organization dashboard numbers. */
@Service
@RequiredArgsConstructor
public class ReportingService {

    private final OrgSupport support;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;
    private final JobPositionRepository positionRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final OrgChangeLogRepository changeLogRepository;

    /** employee id -> level-1 manager id, for the company's active employees. */
    private Map<Long, Long> managerOf(String orgId) {
        Map<Long, Long> out = new HashMap<>();
        jdbc.query("SELECT um.user_id, um.manager_id FROM user_manager um JOIN users u ON u.id = um.user_id "
                        + "WHERE u.organization_id = ? AND COALESCE(um.manager_level, 1) = 1 AND um.enabled = true ORDER BY um.id",
                rs -> {
                    out.putIfAbsent(rs.getLong(1), rs.getLong(2));
                }, orgId);
        return out;
    }

    /** People tree by reporting line: top people (no manager in the company) with nested reports. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> tree() {
        String orgId = support.orgId();
        OrgSupport.Tree units = support.tree(orgId);
        List<User> people = active(orgId);
        Map<Long, User> byId = new HashMap<>();
        people.forEach(u -> byId.put(u.getId(), u));
        Map<Long, Long> managerOf = managerOf(orgId);
        Map<Long, List<User>> reports = new HashMap<>();
        List<User> top = new ArrayList<>();
        for (User u : people) {
            Long m = managerOf.get(u.getId());
            if (m != null && byId.containsKey(m) && !m.equals(u.getId())) reports.computeIfAbsent(m, k -> new ArrayList<>()).add(u);
            else top.add(u);
        }
        top.sort(Comparator.comparing((User u) -> -reports.getOrDefault(u.getId(), List.of()).size())
                .thenComparing(u -> Optional.ofNullable(u.getFullName()).orElse("")));
        Set<Long> seen = new HashSet<>();
        return top.stream().map(u -> node(u, reports, units, seen)).toList();
    }

    /** One person's managers up the line and their direct and indirect reports. */
    @Transactional(readOnly = true)
    public Map<String, Object> forPerson(Long userId) {
        String orgId = support.orgId();
        User user = support.ownUser(userId);
        OrgSupport.Tree units = support.tree(orgId);
        Map<Long, Long> managerOf = managerOf(orgId);
        Map<Long, User> byId = new HashMap<>();
        active(orgId).forEach(u -> byId.put(u.getId(), u));
        List<Map<String, Object>> chain = new ArrayList<>();
        Set<Long> seen = new HashSet<>(Set.of(userId));
        Long m = managerOf.get(userId);
        while (m != null && byId.containsKey(m) && seen.add(m)) {
            chain.add(person(byId.get(m), units));
            m = managerOf.get(m);
        }
        List<Map<String, Object>> direct = new ArrayList<>();
        int indirect = 0;
        Deque<Long> todo = new ArrayDeque<>(List.of(userId));
        Set<Long> visited = new HashSet<>(Set.of(userId));
        while (!todo.isEmpty()) {
            Long cur = todo.poll();
            for (Map.Entry<Long, Long> e : managerOf.entrySet()) {
                if (cur.equals(e.getValue()) && byId.containsKey(e.getKey()) && visited.add(e.getKey())) {
                    if (cur.equals(userId)) direct.add(person(byId.get(e.getKey()), units));
                    else indirect++;
                    todo.add(e.getKey());
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("person", person(user, units));
        out.put("managers", chain);
        out.put("directReports", direct);
        out.put("indirectReportCount", indirect);
        return out;
    }

    /** Numbers for the organization dashboard. */
    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        String orgId = support.orgId();
        OrgSupport.Tree units = support.tree(orgId);
        List<User> people = active(orgId);
        Map<String, Long> byType = new LinkedHashMap<>();
        for (OrgUnitType t : OrgUnitType.values()) {
            long n = units.units.stream().filter(d -> d.getUnitTypeOrDefault() == t).count();
            if (n > 0) byType.put(t.name(), n); // type code; the screen translates it
        }
        LocalDate today = LocalDate.now();
        Map<Long, Long> holders = new HashMap<>();
        assignmentRepository.findAllCurrent(orgId, today).forEach(a -> {
            if (a.getPositionId() != null) holders.merge(a.getPositionId(), 1L, Long::sum);
        });
        long positions = 0, headcount = 0, vacancies = 0;
        for (JobPosition p : positionRepository.findByOrgIdOrderByTitleAsc(orgId)) {
            if (!p.isActive()) continue;
            positions++;
            headcount += p.getHeadcount();
            vacancies += Math.max(0, p.getHeadcount() - holders.getOrDefault(p.getId(), 0L));
        }
        Map<Long, Long> managerOf = managerOf(orgId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("employees", people.size());
        out.put("unassigned", people.stream().filter(u -> u.getDepartment() == null).count());
        out.put("withoutManager", people.stream().filter(u -> !managerOf.containsKey(u.getId())).count());
        out.put("units", units.units.size());
        out.put("unitsWithoutHead", units.units.stream().filter(d -> d.getHeadUserId() == null).count());
        out.put("unitsByType", byType);
        out.put("positions", positions);
        out.put("plannedHeadcount", headcount);
        out.put("vacancies", vacancies);
        out.put("recentChanges", changeLogRepository.findByOrgIdAndEntityTypeNotOrderByCreatedAtDescIdDesc(orgId, "CALENDAR_EVENT", PageRequest.of(0, 15)));
        return out;
    }

    private Map<String, Object> node(User u, Map<Long, List<User>> reports, OrgSupport.Tree units, Set<Long> seen) {
        Map<String, Object> n = person(u, units);
        if (!seen.add(u.getId())) {
            n.put("reports", List.of());
            return n;
        }
        n.put("reports", reports.getOrDefault(u.getId(), List.of()).stream()
                .sorted(Comparator.comparing(x -> Optional.ofNullable(x.getFullName()).orElse("")))
                .map(x -> node(x, reports, units, seen)).toList());
        return n;
    }

    private Map<String, Object> person(User u, OrgSupport.Tree units) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", u.getId());
        p.put("loginId", u.getLoginId());
        p.put("name", Optional.ofNullable(u.getFullName()).orElse(u.getLoginId()));
        p.put("position", u.getPosition());
        p.put("photo", u.getProfilePhoto());
        Long unitId = u.getDepartment() == null ? null : u.getDepartment().getId();
        p.put("unitId", unitId);
        p.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
        p.put("unitPath", units.path(unitId));
        return p;
    }

    private List<User> active(String orgId) {
        return userRepository.findByOrganization_IdOrderByIdDesc(orgId).stream()
                .filter(u -> !"N".equals(u.getActiveStatus())).toList();
    }
}
