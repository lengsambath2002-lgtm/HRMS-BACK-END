package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.CareerGrade;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment.ChangeType;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment.EmploymentType;
import com.kosign.bizweb_lms.org.model.JobLevel;
import com.kosign.bizweb_lms.org.model.JobPosition;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.org.repository.CareerGradeRepository;
import com.kosign.bizweb_lms.org.repository.EmployeeAssignmentRepository;
import com.kosign.bizweb_lms.org.repository.JobLevelRepository;
import com.kosign.bizweb_lms.org.repository.JobPositionRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.kosign.bizweb_lms.org.service.OrgSupport.*;

/**
 * Employee assignments: where each employee works, and the history of transfers, promotions and
 * demotions. The current primary assignment is copied onto the user (department, position text),
 * and its reporting manager becomes the employee's level-1 approver.
 */
@Service
@RequiredArgsConstructor
public class AssignmentService {

    private static final Logger log = LoggerFactory.getLogger(AssignmentService.class);

    private final OrgSupport support;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final JobPositionRepository positionRepository;
    private final JobLevelRepository levelRepository;
    private final CareerGradeRepository gradeRepository;
    private final JdbcTemplate jdbc;
    private final com.kosign.bizweb_lms.employee.repository.ManageUseRepository manageUserRepository;

    // ------------------------------------------------------------------ read

    /** An employee's assignments, newest first, with names filled in. */
    @Transactional(readOnly = true)
    public Map<String, Object> history(Long userId) {
        String orgId = support.orgId();
        User user = support.ownUser(userId);
        Names names = new Names(orgId);
        List<EmployeeAssignment> rows = assignmentRepository.findByOrgIdAndUserIdOrderByStartDateDescIdDesc(orgId, userId);
        LocalDate today = LocalDate.now();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", Map.of("id", user.getId(), "name", Optional.ofNullable(user.getFullName()).orElse(user.getLoginId()),
                "loginId", user.getLoginId()));
        out.put("current", rows.stream().filter(a -> a.isCurrentOn(today)).map(names::view).toList());
        out.put("history", rows.stream().map(names::view).toList());
        return out;
    }

    /** The latest assignment changes in the company (for the dashboard). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> recent(int limit) {
        String orgId = support.orgId();
        Names names = new Names(orgId);
        return assignmentRepository.findRecent(orgId, org.springframework.data.domain.PageRequest.of(0, Math.max(1, Math.min(limit, 100))))
                .stream().map(names::view).toList();
    }

    // ------------------------------------------------------------------ change

    /**
     * Changes an employee's primary assignment from {@code effectiveDate} (default today), or adds an
     * extra assignment when {@code primary} is false. Body: unitId, positionId, jobLevelId,
     * careerGradeId, reportingManagerId, employmentType, effectiveDate, changeType, reason, primary.
     * Fields not given are kept from the current assignment.
     */
    @Transactional
    public Map<String, Object> change(Long userId, Map<String, Object> body) {
        User me = support.require(PERM_EMPLOYEES);
        String orgId = me.getOrganization().getId();
        User user = support.ownUser(userId);
        LocalDate day = date(body.get("effectiveDate"));
        boolean primary = !"false".equalsIgnoreCase(String.valueOf(body.getOrDefault("primary", "true")));

        EmployeeAssignment base = currentPrimary(orgId, user, day);
        EmployeeAssignment next = new EmployeeAssignment();
        next.setOrgId(orgId);
        next.setUserId(userId);
        next.setPrimary(primary);
        next.setStartDate(day);
        next.setReason(OrgUnitService.text(body, "reason"));
        next.setCreatedBy(me.getId());
        if (primary && base != null) {
            next.setUnitId(base.getUnitId());
            next.setPositionId(base.getPositionId());
            next.setJobLevelId(base.getJobLevelId());
            next.setCareerGradeId(base.getCareerGradeId());
            next.setReportingManagerId(base.getReportingManagerId());
            next.setEmploymentType(base.getEmploymentType());
        }
        if (body.containsKey("unitId")) next.setUnitId(checkUnit(orgId, OrgUnitService.longVal(body, "unitId")));
        if (body.containsKey("positionId")) {
            Long pid = OrgUnitService.longVal(body, "positionId");
            JobPosition p = pid == null ? null : positionRepository.findByIdAndOrgId(pid, orgId)
                    .orElseThrow(() -> notFound("Job position not found."));
            next.setPositionId(pid);
            if (p != null) {
                if (!body.containsKey("unitId") && p.getUnitId() != null) next.setUnitId(p.getUnitId());
                if (!body.containsKey("jobLevelId") && p.getJobLevelId() != null) next.setJobLevelId(p.getJobLevelId());
                if (!body.containsKey("careerGradeId") && p.getCareerGradeId() != null) next.setCareerGradeId(p.getCareerGradeId());
            }
        }
        if (body.containsKey("jobLevelId")) {
            Long id = OrgUnitService.longVal(body, "jobLevelId");
            if (id != null) levelRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Job level not found."));
            next.setJobLevelId(id);
        }
        if (body.containsKey("careerGradeId")) {
            Long id = OrgUnitService.longVal(body, "careerGradeId");
            if (id != null) gradeRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Career grade not found."));
            next.setCareerGradeId(id);
        }
        if (body.containsKey("employmentType")) {
            String t = OrgUnitService.text(body, "employmentType");
            try {
                next.setEmploymentType(t == null ? null : EmploymentType.valueOf(t.toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw bad("Unknown employment type: " + t);
            }
        }
        boolean managerGiven = body.containsKey("reportingManagerId") && OrgUnitService.longVal(body, "reportingManagerId") != null;
        if (managerGiven) {
            Long mid = OrgUnitService.longVal(body, "reportingManagerId");
            if (mid.equals(userId)) throw bad("An employee cannot report to themselves.");
            support.ownUser(mid);
            next.setReportingManagerId(mid);
        } else if (primary && (base == null || !Objects.equals(base.getUnitId(), next.getUnitId()))) {
            // New unit: report to its head (always replaces the previous approver).
            next.setReportingManagerId(support.tree(orgId).nearestHead(next.getUnitId(), userId));
        }
        String ct = OrgUnitService.text(body, "changeType");
        try {
            next.setChangeType(ct != null ? ChangeType.valueOf(ct.toUpperCase())
                    : !primary ? ChangeType.ADDITIONAL : inferChange(orgId, base, next));
        } catch (IllegalArgumentException e) {
            throw bad("Unknown change type: " + ct);
        }
        if (next.getUnitId() == null && primary) throw bad("Choose a unit.");

        if (primary) closeOpenPrimary(orgId, userId, day);
        next = assignmentRepository.save(next);
        if (primary && !day.isAfter(LocalDate.now())) apply(user, next);
        support.log(orgId, "ASSIGNMENT", next.getId(), next.getChangeType().name(),
                Map.of("userId", userId, "unitId", String.valueOf(next.getUnitId()),
                        "positionId", String.valueOf(next.getPositionId()), "effectiveDate", day.toString()));
        return history(userId);
    }

    /** Ends an extra (non-primary) assignment, or a primary one with no successor (e.g. leaving). */
    @Transactional
    public Map<String, Object> end(Long assignmentId, Object endDate) {
        User me = support.require(PERM_EMPLOYEES);
        String orgId = me.getOrganization().getId();
        EmployeeAssignment a = assignmentRepository.findByIdAndOrgId(assignmentId, orgId)
                .orElseThrow(() -> notFound("Assignment not found."));
        LocalDate day = date(endDate);
        if (day.isBefore(a.getStartDate())) throw bad("The end date is before the start date.");
        a.setEndDate(day);
        assignmentRepository.save(a);
        support.log(orgId, "ASSIGNMENT", a.getId(), "END", Map.of("userId", a.getUserId(), "endDate", day.toString()));
        return history(a.getUserId());
    }

    /** Used by drag-and-drop: moves the employee into the unit, keeping everything else. */
    @Transactional
    public void transfer(User user, Long unitId, LocalDate effectiveDate, String reason) {
        Map<String, Object> body = new HashMap<>();
        body.put("unitId", unitId);
        body.put("changeType", ChangeType.TRANSFER.name());
        if (effectiveDate != null) body.put("effectiveDate", effectiveDate.toString());
        if (reason != null) body.put("reason", reason);
        // A position belongs to a unit: a person leaving the unit leaves the position too.
        EmployeeAssignment cur = currentPrimary(user.getOrganization().getId(), user, LocalDate.now());
        if (cur != null && cur.getPositionId() != null) {
            positionRepository.findById(cur.getPositionId())
                    .filter(p -> p.getUnitId() != null && !p.getUnitId().equals(unitId))
                    .ifPresent(p -> body.put("positionId", null));
        }
        change(user.getId(), body);
    }

    /**
     * After a unit got a new head or moved: everyone in these units whose reporting manager came from
     * the unit heads gets the new nearest head (their level-1 approver is replaced).
     */
    @Transactional
    public void resyncReportingManagers(String orgId, Collection<Long> unitIds) {
        OrgSupport.Tree tree = support.tree(orgId);
        Set<Long> units = new HashSet<>(unitIds);
        LocalDate today = LocalDate.now();
        for (User u : userRepository.findByOrganization_IdOrderByIdDesc(orgId)) {
            if (u.getDepartment() == null || !units.contains(u.getDepartment().getId())) continue;
            Long head = tree.nearestHead(u.getDepartment().getId(), u.getId());
            EmployeeAssignment cur = currentPrimary(orgId, u, today);
            if (cur != null && !Objects.equals(cur.getReportingManagerId(), head)) {
                cur.setReportingManagerId(head);
                assignmentRepository.save(cur);
            }
            setLevelOneManager(u.getId(), head);
        }
    }

    /** Starts primary assignments that became effective today (future-dated changes). */
    @Scheduled(cron = "0 5 0 * * *")
    @Transactional
    public void applyDueAssignments() {
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> due = jdbc.queryForList(
                "SELECT id FROM org_employee_assignment WHERE is_primary = true AND start_date = ?", today);
        for (Map<String, Object> row : due) {
            assignmentRepository.findById(((Number) row.get("id")).longValue()).ifPresent(a ->
                    userRepository.findById(a.getUserId()).ifPresent(u -> apply(u, a)));
        }
        if (!due.isEmpty()) log.info("Applied {} assignment(s) starting {}", due.size(), today);
    }

    /** Gives every employee without an assignment a starting one from their current department. */
    @Transactional
    public int backfill(String orgId) {
        int n = 0;
        for (User u : userRepository.findByOrganization_IdOrderByIdDesc(orgId)) {
            if (start(u)) n++;
        }
        return n;
    }

    /** Starting (HIRE) assignment for a new or existing employee who has none. True when one was added. */
    @Transactional
    public boolean start(User u) {
        if (u.getOrganization() == null) return false;
        String orgId = u.getOrganization().getId();
        if (assignmentRepository.existsByOrgIdAndUserId(orgId, u.getId())) return false;
        EmployeeAssignment a = new EmployeeAssignment();
        a.setOrgId(orgId);
        a.setUserId(u.getId());
        a.setUnitId(u.getDepartment() == null ? null : u.getDepartment().getId());
        a.setPositionId(positionFor(orgId, a.getUnitId(), u.getPosition()));
        a.setEmploymentType(EmploymentType.FULL_TIME);
        a.setStartDate(u.getHiredDate() != null ? u.getHiredDate() : LocalDate.now());
        a.setPrimary(true);
        a.setChangeType(ChangeType.HIRE);
        a.setReason("Starting record");
        a.setReportingManagerId(levelOneManager(u.getId()));
        if ("N".equals(u.getActiveStatus())) a.setEndDate(a.getStartDate().isAfter(LocalDate.now()) ? a.getStartDate() : LocalDate.now());
        assignmentRepository.save(a);
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private void apply(User user, EmployeeAssignment a) {
        if (a.getUnitId() != null) departmentRepository.findById(a.getUnitId()).ifPresent(user::setDepartment);
        if (a.getPositionId() != null) {
            positionRepository.findById(a.getPositionId()).ifPresent(p -> user.setPosition(p.getTitle()));
        } else if (a.getJobLevelId() != null && (user.getPosition() == null || user.getPosition().isBlank())) {
            levelRepository.findById(a.getJobLevelId()).ifPresent(l -> user.setPosition(l.getName()));
        }
        userRepository.save(user);
        if (a.getReportingManagerId() != null) setLevelOneManager(user.getId(), a.getReportingManagerId());
    }

    /** Replaces the employee's level-1 approver (other levels stay). Null leaves it as it is. */
    void setLevelOneManager(Long userId, Long managerId) {
        if (managerId == null || managerId.equals(userId)) return;
        jdbc.update("DELETE FROM user_manager WHERE user_id = ? AND COALESCE(manager_level, 1) = 1", userId);
        jdbc.update("DELETE FROM user_manager WHERE user_id = ? AND manager_id = ?", userId, managerId);
        com.kosign.bizweb_lms.employee.model.ManageUser row = new com.kosign.bizweb_lms.employee.model.ManageUser();
        row.setUser(userRepository.getReferenceById(userId));
        row.setManager(userRepository.getReferenceById(managerId));
        row.setManagerLevel(1);
        row.setEnabled(true);
        row.setRelationshipType("REPORTING_MANAGER");
        manageUserRepository.saveAndFlush(row);
    }

    private Long levelOneManager(Long userId) {
        return jdbc.queryForList("SELECT manager_id FROM user_manager WHERE user_id = ? AND COALESCE(manager_level, 1) = 1 "
                + "AND enabled = true ORDER BY id LIMIT 1", Long.class, userId).stream().findFirst().orElse(null);
    }

    /** Finds or creates the job position for a free-text position in a unit (used for old data). */
    private Long positionFor(String orgId, Long unitId, String title) {
        if (title == null || title.isBlank()) return null;
        String t = title.trim();
        for (JobPosition p : positionRepository.findByOrgIdOrderByTitleAsc(orgId)) {
            if (p.getTitle().equalsIgnoreCase(t) && Objects.equals(p.getUnitId(), unitId)) {
                long holders = assignmentRepository.countHolders(orgId, p.getId(), LocalDate.now());
                if (holders >= p.getHeadcount()) {
                    p.setHeadcount((int) holders + 1);
                    positionRepository.save(p);
                }
                return p.getId();
            }
        }
        JobPosition p = new JobPosition();
        p.setOrgId(orgId);
        p.setTitle(t);
        p.setUnitId(unitId);
        p.setHeadcount(1);
        String code = OrgUnitService.normalizeCode(t);
        String c = code.isEmpty() ? "POS" : code;
        int i = 2;
        while (positionRepository.existsByOrgIdAndCodeIgnoreCase(orgId, c)) c = code + "-" + i++;
        p.setCode(c);
        return positionRepository.save(p).getId();
    }

    private EmployeeAssignment currentPrimary(String orgId, User user, LocalDate day) {
        return assignmentRepository.findCurrent(orgId, user.getId(), day).stream()
                .filter(EmployeeAssignment::isPrimary).findFirst()
                .orElseGet(() -> assignmentRepository.findByOrgIdAndUserIdOrderByStartDateDescIdDesc(orgId, user.getId())
                        .stream().filter(EmployeeAssignment::isPrimary).findFirst().orElse(null));
    }

    /** Ends the open primary row the day before {@code day}; rows starting on/after it are replaced. */
    private void closeOpenPrimary(String orgId, Long userId, LocalDate day) {
        for (EmployeeAssignment a : assignmentRepository.findOpenPrimary(orgId, userId, day)) {
            if (!a.getStartDate().isBefore(day)) {
                assignmentRepository.delete(a);
            } else {
                a.setEndDate(day.minusDays(1));
                assignmentRepository.save(a);
            }
        }
        assignmentRepository.flush();
    }

    private ChangeType inferChange(String orgId, EmployeeAssignment before, EmployeeAssignment after) {
        if (before == null) return ChangeType.HIRE;
        Integer r0 = rank(orgId, before.getJobLevelId());
        Integer r1 = rank(orgId, after.getJobLevelId());
        if (r0 != null && r1 != null && !r0.equals(r1)) return r1 < r0 ? ChangeType.PROMOTION : ChangeType.DEMOTION;
        Integer g0 = gradeRank(orgId, before.getCareerGradeId());
        Integer g1 = gradeRank(orgId, after.getCareerGradeId());
        if (g0 != null && g1 != null && !g0.equals(g1)) return g1 > g0 ? ChangeType.PROMOTION : ChangeType.DEMOTION;
        if (!Objects.equals(before.getUnitId(), after.getUnitId())) return ChangeType.TRANSFER;
        if (!Objects.equals(before.getPositionId(), after.getPositionId())) return ChangeType.REASSIGNMENT;
        return ChangeType.UPDATE;
    }

    private Integer rank(String orgId, Long levelId) {
        return levelId == null ? null : levelRepository.findByIdAndOrgId(levelId, orgId).map(JobLevel::getRank).orElse(null);
    }

    private Integer gradeRank(String orgId, Long gradeId) {
        return gradeId == null ? null : gradeRepository.findByIdAndOrgId(gradeId, orgId).map(CareerGrade::getRank).orElse(null);
    }

    private Long checkUnit(String orgId, Long unitId) {
        if (unitId == null) return null;
        Department d = support.ownUnit(orgId, unitId);
        if (!d.isActiveUnit()) throw bad("This unit is not active.");
        return unitId;
    }

    private static LocalDate date(Object v) {
        if (v == null || v.toString().isBlank()) return LocalDate.now();
        try {
            return LocalDate.parse(v.toString().substring(0, Math.min(10, v.toString().length())));
        } catch (DateTimeParseException e) {
            throw bad("Dates must look like 2026-12-31.");
        }
    }

    /** Fills in names for assignment rows. */
    private final class Names {
        final OrgSupport.Tree tree;
        final Map<Long, String> positions = new HashMap<>();
        final Map<Long, String> levels = new HashMap<>();
        final Map<Long, String> grades = new HashMap<>();
        final Map<Long, String> people = new HashMap<>();

        Names(String orgId) {
            tree = support.tree(orgId);
            positionRepository.findByOrgIdOrderByTitleAsc(orgId).forEach(p -> positions.put(p.getId(), p.getTitle()));
            levelRepository.findByOrgIdOrderByRankAsc(orgId).forEach(l -> levels.put(l.getId(), l.getName()));
            gradeRepository.findByOrgIdOrderByTrackAscRankAsc(orgId).forEach(g -> grades.put(g.getId(),
                    g.getName() + (g.getTrack() == CareerGrade.Track.MANAGEMENT ? " (Mgmt)" : "")));
            userRepository.findByOrganization_IdOrderByIdDesc(orgId).forEach(u ->
                    people.put(u.getId(), Optional.ofNullable(u.getFullName()).orElse(u.getLoginId())));
        }

        Map<String, Object> view(EmployeeAssignment a) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("userId", a.getUserId());
            m.put("userName", people.get(a.getUserId()));
            m.put("primary", a.isPrimary());
            m.put("changeType", a.getChangeType() == null ? null : a.getChangeType().name());
            m.put("startDate", a.getStartDate());
            m.put("endDate", a.getEndDate());
            m.put("unitId", a.getUnitId());
            m.put("unitName", a.getUnitId() == null || !tree.byId.containsKey(a.getUnitId()) ? null : tree.byId.get(a.getUnitId()).getName());
            m.put("unitPath", tree.path(a.getUnitId()));
            var branch = tree.nearestOfType(a.getUnitId(), com.kosign.bizweb_lms.org.model.OrgUnitType.BRANCH);
            var dept = tree.nearestOfType(a.getUnitId(), com.kosign.bizweb_lms.org.model.OrgUnitType.DEPARTMENT);
            var team = tree.nearestOfType(a.getUnitId(), com.kosign.bizweb_lms.org.model.OrgUnitType.TEAM);
            m.put("branchName", branch == null ? null : branch.getName());
            m.put("departmentName", dept == null ? null : dept.getName());
            m.put("teamName", team == null ? null : team.getName());
            m.put("positionId", a.getPositionId());
            m.put("positionTitle", positions.get(a.getPositionId()));
            m.put("jobLevelId", a.getJobLevelId());
            m.put("jobLevelName", levels.get(a.getJobLevelId()));
            m.put("careerGradeId", a.getCareerGradeId());
            m.put("careerGradeName", grades.get(a.getCareerGradeId()));
            m.put("reportingManagerId", a.getReportingManagerId());
            m.put("reportingManagerName", people.get(a.getReportingManagerId()));
            m.put("employmentType", a.getEmploymentType() == null ? null : a.getEmploymentType().name());
            m.put("reason", a.getReason());
            m.put("createdBy", people.get(a.getCreatedBy()));
            m.put("createdAt", a.getCreatedAt());
            return m;
        }
    }
}
