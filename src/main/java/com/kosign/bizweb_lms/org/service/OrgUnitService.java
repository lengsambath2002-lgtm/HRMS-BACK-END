package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment;
import com.kosign.bizweb_lms.org.model.JobPosition;
import com.kosign.bizweb_lms.org.model.OrgUnitType;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.repository.CompanyRoleRepository;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.org.repository.EmployeeAssignmentRepository;
import com.kosign.bizweb_lms.org.repository.JobPositionRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static com.kosign.bizweb_lms.org.service.OrgSupport.*;

/** The company's organization units: tree, create, edit, drag-move, delete, heads, members, chart. */
@Service
@RequiredArgsConstructor
public class OrgUnitService {

    private final OrgSupport support;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final JobPositionRepository positionRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final AssignmentService assignmentService;
    private final RoleService roleService;
    private final CompanyRoleRepository companyRoleRepository;

    // ------------------------------------------------------------------ read

    /** Unit types in order, for pickers. */
    public List<Map<String, Object>> unitTypes() {
        return Arrays.stream(OrgUnitType.values())
                .map(t -> Map.<String, Object>of("key", t.name(), "label", t.label(), "rank", t.rank()))
                .toList();
    }

    /** The company and its units (flat; each has parentId), with head and head-count details. */
    @Transactional(readOnly = true)
    public Map<String, Object> tree() {
        User me = support.me();
        String orgId = me.getOrganization().getId();
        OrgSupport.Tree tree = support.tree(orgId);
        List<User> people = activeUsers(orgId);
        Map<Long, User> userById = people.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        Map<Long, Long> direct = people.stream().filter(u -> u.getDepartment() != null)
                .collect(Collectors.groupingBy(u -> u.getDepartment().getId(), Collectors.counting()));
        Map<Long, List<Long>> children = OrgTreeRules.childrenOf(tree.parentOf);
        LocalDate today = LocalDate.now();
        Map<Long, Long> holders = new HashMap<>();
        for (EmployeeAssignment a : assignmentRepository.findAllCurrent(orgId, today)) {
            if (a.getPositionId() != null) holders.merge(a.getPositionId(), 1L, Long::sum);
        }
        Map<Long, int[]> posStats = new HashMap<>(); // unit -> [positions, vacancies]
        for (JobPosition p : positionRepository.findByOrgIdOrderByTitleAsc(orgId)) {
            if (p.getUnitId() == null || !p.isActive()) continue;
            int[] s = posStats.computeIfAbsent(p.getUnitId(), k -> new int[2]);
            s[0]++;
            s[1] += Math.max(0, p.getHeadcount() - holders.getOrDefault(p.getId(), 0L).intValue());
        }

        List<Map<String, Object>> nodes = new ArrayList<>();
        for (Department d : tree.units) {
            Map<String, Object> n = node(d, userById);
            long total = 0;
            for (Long u : tree.subtree(d.getId())) total += direct.getOrDefault(u, 0L);
            n.put("memberCount", direct.getOrDefault(d.getId(), 0L));
            n.put("totalCount", total);
            n.put("childCount", children.getOrDefault(d.getId(), List.of()).size());
            int[] s = posStats.getOrDefault(d.getId(), new int[2]);
            n.put("positionCount", s[0]);
            n.put("vacancyCount", s[1]);
            n.put("path", tree.path(d.getId()));
            nodes.add(n);
        }
        Organization org = me.getOrganization();
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> company = new LinkedHashMap<>();
        company.put("id", org.getId());
        company.put("name", org.getName());
        company.put("code", org.getCode());
        out.put("company", company);
        out.put("units", nodes);
        out.put("unassignedCount", people.stream().filter(u -> u.getDepartment() == null).count());
        out.put("employeeCount", people.size());
        return out;
    }

    /** People of a unit (optionally with all sub-units), or the people in no unit when unitId is null. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> members(Long unitId, boolean includeSubUnits) {
        String orgId = support.orgId();
        OrgSupport.Tree tree = support.tree(orgId);
        Set<Long> units;
        if (unitId == null) {
            units = null;
        } else {
            support.ownUnit(orgId, unitId);
            units = includeSubUnits ? tree.subtree(unitId) : Set.of(unitId);
        }
        return activeUsers(orgId).stream()
                .filter(u -> units == null ? u.getDepartment() == null
                        : u.getDepartment() != null && units.contains(u.getDepartment().getId()))
                .sorted(Comparator.comparing((User u) -> !Objects.equals(u.getId(), headOf(tree, u)))
                        .thenComparing(u -> Optional.ofNullable(u.getFullName()).orElse("")))
                .map(u -> person(u, tree))
                .toList();
    }

    /** Everyone in the company with their unit, for the drag source list and pickers. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> people(String q) {
        String orgId = support.orgId();
        OrgSupport.Tree tree = support.tree(orgId);
        String query = q == null ? "" : q.trim().toLowerCase();
        return activeUsers(orgId).stream()
                .filter(u -> query.isEmpty()
                        || contains(u.getFullName(), query) || contains(u.getLoginId(), query)
                        || contains(u.getEmail(), query) || contains(u.getPosition(), query))
                .sorted(Comparator.comparing(u -> Optional.ofNullable(u.getFullName()).orElse("")))
                .map(u -> person(u, tree))
                .toList();
    }

    /**
     * Org chart: units nested with their head and (optionally) members, starting from the company.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> chart(boolean withMembers) {
        User me = support.me();
        String orgId = me.getOrganization().getId();
        OrgSupport.Tree tree = support.tree(orgId);
        List<User> people = activeUsers(orgId);
        Map<Long, User> userById = people.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        Map<Long, List<User>> byUnit = people.stream().filter(u -> u.getDepartment() != null)
                .collect(Collectors.groupingBy(u -> u.getDepartment().getId()));
        Map<Long, List<Long>> children = OrgTreeRules.childrenOf(tree.parentOf);
        List<Map<String, Object>> roots = tree.units.stream()
                .filter(d -> d.getParentId() == null || !tree.byId.containsKey(d.getParentId()))
                .map(d -> chartNode(d, tree, children, userById, byUnit, withMembers))
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("company", Map.of("id", orgId, "name", me.getOrganization().getName()));
        out.put("units", roots);
        return out;
    }

    // ------------------------------------------------------------------ change

    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        User me = support.require(PERM_ORG);
        String orgId = me.getOrganization().getId();
        String name = text(body, "name");
        if (name == null) throw bad("Name is required.");
        OrgUnitType type = type(body, OrgUnitType.DEPARTMENT);
        Long parentId = longVal(body, "parentId");
        OrgSupport.Tree tree = support.tree(orgId);
        if (parentId != null) {
            Department parent = support.ownUnit(orgId, parentId);
            if (!type.mayBeUnder(parent.getUnitTypeOrDefault())) {
                throw bad("A " + type.label() + " cannot be placed under a " + parent.getUnitTypeOrDefault().label() + ".");
            }
        }
        String code = uniqueCode(orgId, Optional.ofNullable(text(body, "code")).orElse(name));
        Department d = new Department();
        d.setOrganization(me.getOrganization());
        d.setName(name);
        d.setDepartmentCode(code);
        d.setUnitType(type);
        d.setDescription(text(body, "description"));
        if (parentId != null) {
            Department parent = tree.byId.get(parentId);
            d.setParent(parent);
            d.setParentDepartmentCode(parent.getDepartmentCode());
        }
        d.setSortOrder((int) tree.units.stream().filter(u -> Objects.equals(u.getParentId(), parentId)).count());
        d.setActive(true);
        d = departmentRepository.save(d);
        Long head = longVal(body, "headUserId");
        if (head != null) setHead(d.getId(), head);
        support.log(orgId, "UNIT", d.getId(), "CREATE", Map.of("name", name, "type", type.name(),
                "parentId", String.valueOf(parentId)));
        return node(departmentRepository.findById(d.getId()).orElseThrow(), Map.of());
    }

    @Transactional
    public Map<String, Object> update(Long id, Map<String, Object> body) {
        User me = support.require(PERM_ORG);
        String orgId = me.getOrganization().getId();
        Department d = support.ownUnit(orgId, id);
        Map<String, Object> before = Map.of("name", d.getName(), "type", d.getUnitTypeOrDefault().name());
        String name = text(body, "name");
        if (body.containsKey("name")) {
            if (name == null) throw bad("Name is required.");
            d.setName(name);
        }
        if (body.containsKey("code")) {
            String code = text(body, "code");
            if (code == null) throw bad("Code is required.");
            code = normalizeCode(code);
            Optional<Department> same = departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(code, orgId);
            if (same.isPresent() && !same.get().getId().equals(id)) throw conflict("Another unit already uses code " + code + ".");
            String old = d.getDepartmentCode();
            d.setDepartmentCode(code);
            // children keep the legacy text link in step
            for (Department c : support.units(orgId)) {
                if (Objects.equals(c.getParentId(), id) || Objects.equals(c.getParentDepartmentCode(), old) && c.getParentId() == null) {
                    if (Objects.equals(c.getParentId(), id)) {
                        c.setParentDepartmentCode(code);
                        departmentRepository.save(c);
                    }
                }
            }
        }
        if (body.containsKey("unitType")) {
            OrgUnitType type = type(body, d.getUnitTypeOrDefault());
            OrgSupport.Tree tree = support.tree(orgId);
            if (d.getParentId() != null && !type.mayBeUnder(tree.typeOf.get(d.getParentId()))) {
                throw bad("A " + type.label() + " cannot sit under a " + tree.typeOf.get(d.getParentId()).label() + ".");
            }
            for (Department c : tree.units) {
                if (Objects.equals(c.getParentId(), id) && !c.getUnitTypeOrDefault().mayBeUnder(type)) {
                    throw bad("Sub-unit " + c.getName() + " (" + c.getUnitTypeOrDefault().label()
                            + ") cannot sit under a " + type.label() + ". Move it first.");
                }
            }
            d.setUnitType(type);
        }
        if (body.containsKey("description")) d.setDescription(text(body, "description"));
        if (body.containsKey("active")) {
            boolean active = Boolean.parseBoolean(String.valueOf(body.get("active")));
            if (!active && userRepository.countByDepartment_Id(id) > 0) {
                throw conflict("Move the people out of this unit before deactivating it.");
            }
            d.setActive(active);
        }
        departmentRepository.save(d);
        if (body.containsKey("headUserId")) setHead(id, longVal(body, "headUserId"));
        support.log(orgId, "UNIT", id, "UPDATE", Map.of("before", before, "change", body));
        return node(departmentRepository.findById(id).orElseThrow(), Map.of());
    }

    /** Drag-and-drop: put the unit under {@code parentId} (null = top level) at {@code index}. */
    @Transactional
    public Map<String, Object> move(Long id, Long parentId, Integer index) {
        User me = support.require(PERM_ORG);
        String orgId = me.getOrganization().getId();
        OrgSupport.Tree tree = support.tree(orgId);
        Department d = tree.byId.get(id);
        if (d == null) throw notFound("Unit not found.");
        String why = OrgTreeRules.whyNotMove(tree.parentOf, tree.typeOf, id, parentId);
        if (why != null) throw bad(why);
        Long oldParent = d.getParentId();
        Department parent = parentId == null ? null : tree.byId.get(parentId);
        d.setParent(parent);
        d.setParentDepartmentCode(parent == null ? null : parent.getDepartmentCode());
        List<Long> siblings = tree.units.stream()
                .filter(u -> Objects.equals(u.getParentId(), parentId) && !u.getId().equals(id))
                .sorted(Comparator.comparing((Department u) -> Optional.ofNullable(u.getSortOrder()).orElse(0))
                        .thenComparing(Department::getName))
                .map(Department::getId).collect(Collectors.toList());
        List<Long> order = OrgTreeRules.reorder(siblings, id, index == null ? siblings.size() : index);
        for (int i = 0; i < order.size(); i++) {
            Department s = order.get(i).equals(id) ? d : tree.byId.get(order.get(i));
            s.setSortOrder(i);
            departmentRepository.save(s);
        }
        if (!Objects.equals(oldParent, parentId)) {
            // Heads above have changed for everyone in the moved branch.
            assignmentService.resyncReportingManagers(orgId, OrgTreeRules.subtree(tree.parentOf, id));
        }
        support.log(orgId, "UNIT", id, "MOVE", Map.of("fromParentId", String.valueOf(oldParent),
                "toParentId", String.valueOf(parentId), "index", String.valueOf(index)));
        return tree();
    }

    @Transactional
    public void delete(Long id) {
        User me = support.require(PERM_ORG);
        String orgId = me.getOrganization().getId();
        Department d = support.ownUnit(orgId, id);
        if (departmentRepository.countByParent_Id(id) > 0) throw conflict("Move or delete the sub-units first.");
        if (userRepository.countByDepartment_Id(id) > 0) throw conflict("Move the people out of this unit first.");
        if (positionRepository.countByOrgIdAndUnitId(orgId, id) > 0) throw conflict("Move or delete this unit's job positions first.");
        departmentRepository.delete(d);
        support.log(orgId, "UNIT", id, "DELETE", Map.of("name", d.getName()));
    }

    /**
     * Makes {@code userId} the head of the unit (null removes the head). The head gets the company's
     * Manager role if they only had the Employee role, and everyone below now reports to them.
     */
    @Transactional
    public Map<String, Object> setHead(Long unitId, Long userId) {
        User me = support.require(PERM_ORG);
        String orgId = me.getOrganization().getId();
        Department d = support.ownUnit(orgId, unitId);
        Long old = d.getHeadUserId();
        if (userId != null) {
            User head = support.ownUser(userId);
            if ("N".equals(head.getActiveStatus())) throw bad("This employee is not active.");
            if (head.getRoles() == null || head.getRoles().isEmpty()
                    || (head.getRoles().size() == 1 && head.getRoles().contains(Role.USER))) {
                companyRoleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(orgId, Role.MANAGER_ADMIN)
                        .ifPresent(r -> {
                            roleService.assign(head, r.getId());
                            userRepository.save(head);
                        });
            }
        }
        d.setHeadUserId(userId);
        departmentRepository.save(d);
        if (!Objects.equals(old, userId)) {
            OrgSupport.Tree tree = support.tree(orgId);
            assignmentService.resyncReportingManagers(orgId, tree.subtree(unitId));
            support.log(orgId, "UNIT", unitId, "SET_HEAD", Map.of("from", String.valueOf(old), "to", String.valueOf(userId)));
        }
        return node(d, Map.of());
    }

    /** Drag-and-drop people into a unit: each is transferred (history kept, approver = unit head). */
    @Transactional
    public List<Map<String, Object>> addMembers(Long unitId, List<Long> userIds, LocalDate effectiveDate, String reason) {
        User me = support.require(PERM_EMPLOYEES);
        String orgId = me.getOrganization().getId();
        Department unit = support.ownUnit(orgId, unitId);
        if (!unit.isActiveUnit()) throw bad("This unit is not active.");
        if (userIds == null || userIds.isEmpty()) throw bad("Choose at least one employee.");
        for (Long uid : userIds) {
            User u = support.ownUser(uid);
            if (u.getDepartment() != null && u.getDepartment().getId().equals(unitId)) continue;
            assignmentService.transfer(u, unitId, effectiveDate, reason);
        }
        return members(unitId, false);
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Object> chartNode(Department d, OrgSupport.Tree tree, Map<Long, List<Long>> children,
                                          Map<Long, User> userById, Map<Long, List<User>> byUnit, boolean withMembers) {
        Map<String, Object> n = node(d, userById);
        List<User> members = byUnit.getOrDefault(d.getId(), List.of());
        n.put("memberCount", members.size());
        if (withMembers) {
            n.put("members", members.stream()
                    .filter(u -> !u.getId().equals(d.getHeadUserId()))
                    .sorted(Comparator.comparing(u -> Optional.ofNullable(u.getFullName()).orElse("")))
                    .map(u -> person(u, tree)).toList());
        }
        n.put("children", children.getOrDefault(d.getId(), List.of()).stream()
                .map(tree.byId::get)
                .sorted(Comparator.comparing((Department u) -> Optional.ofNullable(u.getSortOrder()).orElse(0))
                        .thenComparing(Department::getName))
                .map(c -> chartNode(c, tree, children, userById, byUnit, withMembers))
                .toList());
        return n;
    }

    private Map<String, Object> node(Department d, Map<Long, User> userById) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("id", d.getId());
        n.put("name", d.getName());
        n.put("code", d.getDepartmentCode());
        n.put("type", d.getUnitTypeOrDefault().name());
        n.put("typeLabel", d.getUnitTypeOrDefault().label());
        n.put("parentId", d.getParentId());
        n.put("sortOrder", Optional.ofNullable(d.getSortOrder()).orElse(0));
        n.put("active", d.isActiveUnit());
        n.put("description", d.getDescription());
        n.put("headUserId", d.getHeadUserId());
        User head = d.getHeadUserId() == null ? null
                : userById.containsKey(d.getHeadUserId()) ? userById.get(d.getHeadUserId())
                : userRepository.findById(d.getHeadUserId()).orElse(null);
        n.put("head", head == null ? null : Map.of(
                "id", head.getId(),
                "name", Optional.ofNullable(head.getFullName()).orElse(head.getLoginId()),
                "position", Optional.ofNullable(head.getPosition()).orElse(""),
                "photo", Optional.ofNullable(head.getProfilePhoto()).orElse("")));
        return n;
    }

    private Map<String, Object> person(User u, OrgSupport.Tree tree) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", u.getId());
        p.put("loginId", u.getLoginId());
        p.put("name", Optional.ofNullable(u.getFullName()).orElse(u.getLoginId()));
        p.put("position", u.getPosition());
        p.put("email", u.getEmail());
        p.put("photo", u.getProfilePhoto());
        Long unitId = u.getDepartment() == null ? null : u.getDepartment().getId();
        p.put("unitId", unitId);
        p.put("unitName", u.getDepartment() == null ? null : u.getDepartment().getName());
        p.put("unitPath", tree.path(unitId));
        p.put("isHead", unitId != null && Objects.equals(tree.headOf.get(unitId), u.getId()));
        return p;
    }

    private Long headOf(OrgSupport.Tree tree, User u) {
        return u.getDepartment() == null ? null : tree.headOf.get(u.getDepartment().getId());
    }

    private List<User> activeUsers(String orgId) {
        return userRepository.findByOrganization_IdOrderByIdDesc(orgId).stream()
                .filter(u -> !"N".equals(u.getActiveStatus()))
                .toList();
    }

    private String uniqueCode(String orgId, String wanted) {
        String base = normalizeCode(wanted);
        if (base.isEmpty()) base = "UNIT";
        String code = base;
        int i = 2;
        while (departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(code, orgId).isPresent()) {
            code = base + "-" + i++;
        }
        return code;
    }

    static String normalizeCode(String s) {
        String c = s.trim().toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        return c.length() > 30 ? c.substring(0, 30) : c;
    }

    private static boolean contains(String s, String q) {
        return s != null && s.toLowerCase().contains(q);
    }

    static String text(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    static Long longVal(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null || v.toString().isBlank() || "null".equals(v.toString())) return null;
        try {
            return Long.valueOf(v.toString());
        } catch (NumberFormatException e) {
            throw bad("Invalid " + key + ".");
        }
    }

    private static OrgUnitType type(Map<String, Object> body, OrgUnitType fallback) {
        String t = text(body, "unitType");
        if (t == null) return fallback;
        try {
            return OrgUnitType.valueOf(t.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw bad("Unknown unit type: " + t);
        }
    }
}
