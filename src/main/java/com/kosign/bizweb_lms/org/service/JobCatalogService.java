package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.CareerGrade;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment;
import com.kosign.bizweb_lms.org.model.JobLevel;
import com.kosign.bizweb_lms.org.model.JobPosition;
import com.kosign.bizweb_lms.org.repository.CareerGradeRepository;
import com.kosign.bizweb_lms.org.repository.EmployeeAssignmentRepository;
import com.kosign.bizweb_lms.org.repository.JobLevelRepository;
import com.kosign.bizweb_lms.org.repository.JobPositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

import static com.kosign.bizweb_lms.org.service.OrgSupport.*;
import static com.kosign.bizweb_lms.org.service.OrgUnitService.longVal;
import static com.kosign.bizweb_lms.org.service.OrgUnitService.text;

/** Job levels, career grades and job positions of a company. */
@Service
@RequiredArgsConstructor
public class JobCatalogService {

    /** code, name, managerial */
    private static final Object[][] DEFAULT_LEVELS = {
            {"BOARD", "Board", true}, {"EXECUTIVE", "Executive", true}, {"C_LEVEL", "C-Level", true},
            {"DIRECTOR", "Director", true}, {"GENERAL_MANAGER", "General Manager", true},
            {"DEPARTMENT_MANAGER", "Department Manager", true}, {"SUPERVISOR", "Supervisor", true},
            {"SENIOR_PROFESSIONAL", "Senior Professional", false}, {"PROFESSIONAL", "Professional", false},
            {"JUNIOR", "Junior", false}, {"INTERN", "Intern", false}};

    private static final String[] DEFAULT_GRADES = {"Entry", "Junior", "Intermediate", "Senior", "Lead", "Principal", "Expert"};

    private final OrgSupport support;
    private final JobLevelRepository levelRepository;
    private final CareerGradeRepository gradeRepository;
    private final JobPositionRepository positionRepository;
    private final EmployeeAssignmentRepository assignmentRepository;

    // ------------------------------------------------------------------ defaults

    /** Default job levels and career grades (both tracks) for a company that has none. */
    @Transactional
    public void ensureDefaults(String orgId) {
        if (!levelRepository.existsByOrgId(orgId)) {
            for (int i = 0; i < DEFAULT_LEVELS.length; i++) {
                JobLevel l = new JobLevel();
                l.setOrgId(orgId);
                l.setCode((String) DEFAULT_LEVELS[i][0]);
                l.setName((String) DEFAULT_LEVELS[i][1]);
                l.setManagerial((Boolean) DEFAULT_LEVELS[i][2]);
                l.setRank(i + 1);
                levelRepository.save(l);
            }
        }
        if (!gradeRepository.existsByOrgId(orgId)) {
            for (CareerGrade.Track track : CareerGrade.Track.values()) {
                for (int i = 0; i < DEFAULT_GRADES.length; i++) {
                    CareerGrade g = new CareerGrade();
                    g.setOrgId(orgId);
                    g.setTrack(track);
                    g.setName(DEFAULT_GRADES[i]);
                    g.setCode((track == CareerGrade.Track.MANAGEMENT ? "M" : "IC") + (i + 1));
                    g.setRank(i + 1);
                    gradeRepository.save(g);
                }
            }
        }
    }

    // ------------------------------------------------------------------ job levels

    public List<JobLevel> levels() {
        String orgId = support.orgId();
        ensureDefaults(orgId);
        return levelRepository.findByOrgIdOrderByRankAsc(orgId);
    }

    @Transactional
    public JobLevel saveLevel(Long id, Map<String, Object> body) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        JobLevel l = id == null ? new JobLevel() : levelRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> notFound("Job level not found."));
        if (id == null) {
            l.setOrgId(orgId);
            l.setRank(levelRepository.findByOrgIdOrderByRankAsc(orgId).size() + 1);
        }
        String name = text(body, "name");
        if (name != null) l.setName(name);
        if (l.getName() == null) throw bad("Name is required.");
        String code = Optional.ofNullable(text(body, "code")).map(OrgUnitService::normalizeCode).orElse(null);
        if (code == null && l.getCode() == null) code = OrgUnitService.normalizeCode(l.getName());
        if (code != null && !code.equals(l.getCode())) {
            if (levelRepository.existsByOrgIdAndCodeIgnoreCase(orgId, code)) throw conflict("Code " + code + " is already used.");
            l.setCode(code);
        }
        if (body.containsKey("rank")) l.setRank(Math.max(1, Optional.ofNullable(longVal(body, "rank")).orElse(1L).intValue()));
        if (body.containsKey("managerial")) l.setManagerial(Boolean.parseBoolean(String.valueOf(body.get("managerial"))));
        if (body.containsKey("active")) l.setActive(Boolean.parseBoolean(String.valueOf(body.get("active"))));
        l = levelRepository.save(l);
        support.log(orgId, "JOB_LEVEL", l.getId(), id == null ? "CREATE" : "UPDATE", body);
        return l;
    }

    @Transactional
    public void deleteLevel(Long id) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        JobLevel l = levelRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Job level not found."));
        if (positionRepository.countByOrgIdAndJobLevelId(orgId, id) > 0) throw conflict("Job positions still use this level.");
        if (assignmentRepository.findAllCurrent(orgId, LocalDate.now()).stream().anyMatch(a -> id.equals(a.getJobLevelId()))) {
            throw conflict("Employees still have this level. Deactivate it instead.");
        }
        levelRepository.delete(l);
        support.log(orgId, "JOB_LEVEL", id, "DELETE", Map.of("name", l.getName()));
    }

    /** Sets the seniority order of all levels: ids from most to least senior. */
    @Transactional
    public List<JobLevel> reorderLevels(List<Long> ids) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        List<JobLevel> all = levelRepository.findByOrgIdOrderByRankAsc(orgId);
        Map<Long, JobLevel> byId = new HashMap<>();
        all.forEach(l -> byId.put(l.getId(), l));
        int rank = 1;
        for (Long id : ids) {
            JobLevel l = byId.remove(id);
            if (l == null) throw notFound("Job level not found.");
            l.setRank(rank++);
        }
        for (JobLevel l : all) if (byId.containsKey(l.getId())) l.setRank(rank++);
        levelRepository.saveAll(all);
        return levelRepository.findByOrgIdOrderByRankAsc(orgId);
    }

    // ------------------------------------------------------------------ career grades

    public List<CareerGrade> grades() {
        String orgId = support.orgId();
        ensureDefaults(orgId);
        return gradeRepository.findByOrgIdOrderByTrackAscRankAsc(orgId);
    }

    @Transactional
    public CareerGrade saveGrade(Long id, Map<String, Object> body) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        CareerGrade g = id == null ? new CareerGrade() : gradeRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> notFound("Career grade not found."));
        if (id == null) g.setOrgId(orgId);
        String name = text(body, "name");
        if (name != null) g.setName(name);
        if (g.getName() == null) throw bad("Name is required.");
        String track = text(body, "track");
        if (track != null) {
            try {
                g.setTrack(CareerGrade.Track.valueOf(track.toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw bad("Track must be MANAGEMENT or INDIVIDUAL.");
            }
        }
        if (g.getTrack() == null) g.setTrack(CareerGrade.Track.INDIVIDUAL);
        if (body.containsKey("rank")) g.setRank(Math.max(1, Optional.ofNullable(longVal(body, "rank")).orElse(1L).intValue()));
        if (g.getRank() == null) {
            g.setRank((int) gradeRepository.findByOrgIdOrderByTrackAscRankAsc(orgId).stream()
                    .filter(x -> x.getTrack() == g.getTrack()).count() + 1);
        }
        String code = Optional.ofNullable(text(body, "code")).map(OrgUnitService::normalizeCode).orElse(null);
        if (code == null && g.getCode() == null) {
            code = (g.getTrack() == CareerGrade.Track.MANAGEMENT ? "M" : "IC") + g.getRank();
            String base = code;
            int i = 2;
            while (gradeRepository.existsByOrgIdAndCodeIgnoreCase(orgId, code)) code = base + "_" + i++;
        }
        if (code != null && !code.equals(g.getCode())) {
            if (gradeRepository.existsByOrgIdAndCodeIgnoreCase(orgId, code)) throw conflict("Code " + code + " is already used.");
            g.setCode(code);
        }
        if (body.containsKey("active")) g.setActive(Boolean.parseBoolean(String.valueOf(body.get("active"))));
        CareerGrade saved = gradeRepository.save(g);
        support.log(orgId, "CAREER_GRADE", saved.getId(), id == null ? "CREATE" : "UPDATE", body);
        return saved;
    }

    @Transactional
    public void deleteGrade(Long id) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        CareerGrade g = gradeRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Career grade not found."));
        if (positionRepository.countByOrgIdAndCareerGradeId(orgId, id) > 0) throw conflict("Job positions still use this grade.");
        if (assignmentRepository.findAllCurrent(orgId, LocalDate.now()).stream().anyMatch(a -> id.equals(a.getCareerGradeId()))) {
            throw conflict("Employees still have this grade. Deactivate it instead.");
        }
        gradeRepository.delete(g);
        support.log(orgId, "CAREER_GRADE", id, "DELETE", Map.of("name", g.getName()));
    }

    // ------------------------------------------------------------------ positions

    /** Positions with unit, level, grade, holders and vacancies. Optional filter by unit. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> positions(Long unitId) {
        String orgId = support.orgId();
        OrgSupport.Tree tree = support.tree(orgId);
        Map<Long, String> levels = new HashMap<>();
        levelRepository.findByOrgIdOrderByRankAsc(orgId).forEach(l -> levels.put(l.getId(), l.getName()));
        Map<Long, String> grades = new HashMap<>();
        gradeRepository.findByOrgIdOrderByTrackAscRankAsc(orgId).forEach(g -> grades.put(g.getId(), g.getName()));
        Map<Long, List<Long>> holders = new HashMap<>();
        for (EmployeeAssignment a : assignmentRepository.findAllCurrent(orgId, LocalDate.now())) {
            if (a.getPositionId() != null) holders.computeIfAbsent(a.getPositionId(), k -> new ArrayList<>()).add(a.getUserId());
        }
        List<JobPosition> all = positionRepository.findByOrgIdOrderByTitleAsc(orgId);
        Map<Long, String> titles = new HashMap<>();
        all.forEach(p -> titles.put(p.getId(), p.getTitle()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (JobPosition p : all) {
            if (unitId != null && !unitId.equals(p.getUnitId())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("code", p.getCode());
            m.put("title", p.getTitle());
            m.put("unitId", p.getUnitId());
            m.put("unitName", p.getUnitId() == null || !tree.byId.containsKey(p.getUnitId()) ? null : tree.byId.get(p.getUnitId()).getName());
            m.put("unitPath", tree.path(p.getUnitId()));
            m.put("jobLevelId", p.getJobLevelId());
            m.put("jobLevelName", levels.get(p.getJobLevelId()));
            m.put("careerGradeId", p.getCareerGradeId());
            m.put("careerGradeName", grades.get(p.getCareerGradeId()));
            m.put("reportsToPositionId", p.getReportsToPositionId());
            m.put("reportsToTitle", titles.get(p.getReportsToPositionId()));
            m.put("headcount", p.getHeadcount());
            List<Long> h = holders.getOrDefault(p.getId(), List.of());
            m.put("filled", h.size());
            m.put("vacancies", Math.max(0, p.getHeadcount() - h.size()));
            m.put("holderIds", h);
            m.put("description", p.getDescription());
            m.put("active", p.isActive());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> savePosition(Long id, Map<String, Object> body) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        JobPosition p = id == null ? new JobPosition() : positionRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> notFound("Job position not found."));
        if (id == null) p.setOrgId(orgId);
        String title = text(body, "title");
        if (title != null) p.setTitle(title);
        if (p.getTitle() == null) throw bad("Title is required.");
        if (body.containsKey("unitId")) {
            Long u = longVal(body, "unitId");
            if (u != null) support.ownUnit(orgId, u);
            p.setUnitId(u);
        }
        if (body.containsKey("jobLevelId")) {
            Long l = longVal(body, "jobLevelId");
            if (l != null) levelRepository.findByIdAndOrgId(l, orgId).orElseThrow(() -> notFound("Job level not found."));
            p.setJobLevelId(l);
        }
        if (body.containsKey("careerGradeId")) {
            Long g = longVal(body, "careerGradeId");
            if (g != null) gradeRepository.findByIdAndOrgId(g, orgId).orElseThrow(() -> notFound("Career grade not found."));
            p.setCareerGradeId(g);
        }
        if (body.containsKey("reportsToPositionId")) {
            Long r = longVal(body, "reportsToPositionId");
            if (r != null) {
                if (r.equals(p.getId())) throw bad("A position cannot report to itself.");
                positionRepository.findByIdAndOrgId(r, orgId).orElseThrow(() -> notFound("Reports-to position not found."));
                // no loops in the reporting line
                Long cur = r;
                Set<Long> seen = new HashSet<>();
                while (cur != null && seen.add(cur)) {
                    if (cur.equals(p.getId())) throw bad("That would make the reporting line go in a circle.");
                    cur = positionRepository.findById(cur).map(JobPosition::getReportsToPositionId).orElse(null);
                }
            }
            p.setReportsToPositionId(r);
        }
        if (body.containsKey("headcount")) {
            Long h = longVal(body, "headcount");
            if (h == null || h < 0 || h > 10000) throw bad("Headcount must be between 0 and 10000.");
            p.setHeadcount(h.intValue());
        }
        if (body.containsKey("description")) p.setDescription(text(body, "description"));
        if (body.containsKey("active")) p.setActive(Boolean.parseBoolean(String.valueOf(body.get("active"))));
        String code = Optional.ofNullable(text(body, "code")).map(OrgUnitService::normalizeCode).orElse(null);
        if (code == null && p.getCode() == null) {
            String base = OrgUnitService.normalizeCode(p.getTitle());
            code = base.isEmpty() ? "POS" : base;
            int i = 2;
            while (positionRepository.existsByOrgIdAndCodeIgnoreCase(orgId, code)) code = base + "-" + i++;
        }
        if (code != null && !code.equals(p.getCode())) {
            if (positionRepository.existsByOrgIdAndCodeIgnoreCase(orgId, code)) throw conflict("Code " + code + " is already used.");
            p.setCode(code);
        }
        p = positionRepository.save(p);
        support.log(orgId, "POSITION", p.getId(), id == null ? "CREATE" : "UPDATE", body);
        Long pid = p.getId();
        return positions(null).stream().filter(m -> pid.equals(m.get("id"))).findFirst().orElseThrow();
    }

    @Transactional
    public void deletePosition(Long id) {
        User me = support.require(PERM_JOBS);
        String orgId = me.getOrganization().getId();
        JobPosition p = positionRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Job position not found."));
        if (assignmentRepository.countHolders(orgId, id, LocalDate.now()) > 0) throw conflict("Employees hold this position. Move them first.");
        if (positionRepository.countByOrgIdAndReportsToPositionId(orgId, id) > 0) throw conflict("Other positions report to this one.");
        positionRepository.delete(p);
        support.log(orgId, "POSITION", id, "DELETE", Map.of("title", p.getTitle()));
    }
}
