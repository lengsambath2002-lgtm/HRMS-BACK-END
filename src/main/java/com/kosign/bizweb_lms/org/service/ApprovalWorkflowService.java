package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.ApprovalDelegation;
import com.kosign.bizweb_lms.org.model.ApprovalStep;
import com.kosign.bizweb_lms.org.model.ApprovalStep.ApproverType;
import com.kosign.bizweb_lms.org.model.ApprovalWorkflow;
import com.kosign.bizweb_lms.org.model.ApprovalWorkflow.RequestType;
import com.kosign.bizweb_lms.org.model.EmployeeAssignment;
import com.kosign.bizweb_lms.org.model.OrgUnitType;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.org.repository.ApprovalDelegationRepository;
import com.kosign.bizweb_lms.org.repository.ApprovalWorkflowRepository;
import com.kosign.bizweb_lms.org.repository.EmployeeAssignmentRepository;
import com.kosign.bizweb_lms.employee.dto.ManagerDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

import static com.kosign.bizweb_lms.org.service.OrgSupport.*;
import static com.kosign.bizweb_lms.org.service.OrgUnitService.longVal;
import static com.kosign.bizweb_lms.org.service.OrgUnitService.text;

/**
 * Configurable approval workflows and delegations, and the resolution of an employee's approvers
 * for a kind of request. Leave and overtime ask {@link #resolve} first and fall back to the
 * employee's manually assigned managers when no workflow applies.
 */
@Service
@RequiredArgsConstructor
public class ApprovalWorkflowService {

    private final OrgSupport support;
    private final ApprovalWorkflowRepository workflowRepository;
    private final ApprovalDelegationRepository delegationRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;

    // ------------------------------------------------------------------ resolution

    /**
     * Approvers of {@code employee} for a request of this type, level 1 first, with delegations
     * applied. Empty when no workflow applies to the employee (callers then use manual managers).
     */
    @Transactional(readOnly = true)
    public List<ManagerDto> resolve(User employee, RequestType type, LocalDate day) {
        if (employee == null || employee.getOrganization() == null) return List.of();
        String orgId = employee.getOrganization().getId();
        OrgSupport.Tree tree = support.tree(orgId);
        ApprovalWorkflow wf = workflowFor(orgId, tree, employee, type);
        if (wf == null) return List.of();
        LocalDate on = day == null ? LocalDate.now() : day;
        List<ManagerDto> out = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        int level = 1;
        for (ApprovalStep step : wf.getSteps()) {
            Long approver = approverFor(step, employee, tree, orgId);
            approver = delegateOf(orgId, approver, type, on);
            if (approver == null || approver.equals(employee.getId()) || !used.add(approver)) continue;
            Optional<User> u = userRepository.findById(approver)
                    .filter(x -> x.getOrganization() != null && orgId.equals(x.getOrganization().getId()))
                    .filter(x -> !"N".equals(x.getActiveStatus()));
            if (u.isEmpty()) continue;
            out.add(new ManagerDto(u.get().getId(), Optional.ofNullable(u.get().getFullName()).orElse(u.get().getLoginId()),
                    u.get().getLoginId(), level, "workflow-level-" + level));
            level++;
        }
        return out;
    }

    /** What the workflow would give for an employee (for the settings screen). */
    @Transactional(readOnly = true)
    public Map<String, Object> preview(Long userId, String type) {
        User u = support.ownUser(userId);
        RequestType rt = requestType(type);
        OrgSupport.Tree tree = support.tree(u.getOrganization().getId());
        ApprovalWorkflow wf = workflowFor(u.getOrganization().getId(), tree, u, rt);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("workflow", wf == null ? null : Map.of("id", wf.getId(), "name", wf.getName()));
        out.put("approvers", resolve(u, rt, LocalDate.now()));
        out.put("usesManualManagers", wf == null);
        return out;
    }

    private ApprovalWorkflow workflowFor(String orgId, OrgSupport.Tree tree, User employee, RequestType type) {
        List<ApprovalWorkflow> all = workflowRepository.findByOrgIdAndRequestTypeAndActiveTrue(orgId, type);
        if (all.isEmpty()) return null;
        Long unitId = employee.getDepartment() == null ? null : employee.getDepartment().getId();
        List<Long> chain = new ArrayList<>();
        if (unitId != null) {
            chain.add(unitId);
            chain.addAll(OrgTreeRules.ancestors(tree.parentOf, unitId));
        }
        for (Long u : chain) {
            for (ApprovalWorkflow wf : all) if (u.equals(wf.getUnitId())) return wf;
        }
        return all.stream().filter(wf -> wf.getUnitId() == null).findFirst().orElse(null);
    }

    private Long approverFor(ApprovalStep step, User employee, OrgSupport.Tree tree, String orgId) {
        Long unitId = employee.getDepartment() == null ? null : employee.getDepartment().getId();
        return switch (step.getApproverType()) {
            case REPORTING_MANAGER -> {
                Long m = assignmentRepository.findCurrent(orgId, employee.getId(), LocalDate.now()).stream()
                        .filter(EmployeeAssignment::isPrimary).map(EmployeeAssignment::getReportingManagerId)
                        .filter(Objects::nonNull).findFirst().orElse(null);
                if (m == null) {
                    m = jdbc.queryForList("SELECT manager_id FROM user_manager WHERE user_id = ? AND COALESCE(manager_level, 1) = 1 "
                            + "AND enabled = true ORDER BY id LIMIT 1", Long.class, employee.getId()).stream().findFirst().orElse(null);
                }
                yield m != null ? m : tree.nearestHead(unitId, employee.getId());
            }
            case UNIT_HEAD -> tree.nearestHead(unitId, employee.getId());
            case PARENT_UNIT_HEAD -> {
                Long parent = unitId == null ? null : tree.parentOf.get(unitId);
                yield parent == null ? null : tree.nearestHead(parent, employee.getId());
            }
            case UNIT_TYPE_HEAD -> {
                OrgUnitType t;
                try {
                    t = step.getUnitType() == null ? null : OrgUnitType.valueOf(step.getUnitType());
                } catch (IllegalArgumentException e) {
                    t = null;
                }
                yield OrgTreeRules.nearestHeadOfType(tree.parentOf, tree.headOf, tree.typeOf, unitId, t, employee.getId());
            }
            case HR_ADMIN -> userRepository.findByOrganization_IdOrderByIdDesc(orgId).stream()
                    .filter(x -> x.getRoles() != null && x.getRoles().contains(Role.HR_ADMIN))
                    .filter(x -> !"N".equals(x.getActiveStatus()) && !x.getId().equals(employee.getId()))
                    .map(User::getId).min(Comparator.naturalOrder()).orElse(null);
            case SPECIFIC_USER -> step.getApproverUserId();
        };
    }

    /** Follows active delegations (at most 5 hops, no loops). */
    private Long delegateOf(String orgId, Long approver, RequestType type, LocalDate day) {
        Long cur = approver;
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < 5 && cur != null && seen.add(cur); i++) {
            Long c = cur;
            Optional<ApprovalDelegation> d = delegationRepository.findByOrgIdAndDelegatorIdAndActiveTrue(orgId, c).stream()
                    .filter(x -> x.appliesOn(day, type)).findFirst();
            if (d.isEmpty()) break;
            cur = d.get().getDelegateId();
        }
        return cur;
    }

    // ------------------------------------------------------------------ workflows CRUD

    public List<Map<String, Object>> list() {
        String orgId = support.orgId();
        OrgSupport.Tree tree = support.tree(orgId);
        Map<Long, String> names = new HashMap<>();
        userRepository.findByOrganization_IdOrderByIdDesc(orgId).forEach(u ->
                names.put(u.getId(), Optional.ofNullable(u.getFullName()).orElse(u.getLoginId())));
        return workflowRepository.findByOrgIdOrderByRequestTypeAscIdAsc(orgId).stream().map(wf -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", wf.getId());
            m.put("name", wf.getName());
            m.put("requestType", wf.getRequestType().name());
            m.put("unitId", wf.getUnitId());
            m.put("unitPath", wf.getUnitId() == null ? null : tree.path(wf.getUnitId()));
            m.put("active", wf.isActive());
            m.put("steps", wf.getSteps().stream().map(s -> {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("level", s.getLevel());
                sm.put("approverType", s.getApproverType().name());
                sm.put("approverUserId", s.getApproverUserId());
                sm.put("approverName", names.get(s.getApproverUserId()));
                sm.put("unitType", s.getUnitType());
                return sm;
            }).toList());
            return m;
        }).toList();
    }

    /** Body: name, requestType, unitId (null = company default), active, steps:[{approverType, approverUserId, unitType}]. */
    @Transactional
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> save(Long id, Map<String, Object> body) {
        User me = support.require(PERM_WORKFLOWS);
        String orgId = me.getOrganization().getId();
        ApprovalWorkflow wf = id == null ? new ApprovalWorkflow() : workflowRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> notFound("Workflow not found."));
        if (id == null) wf.setOrgId(orgId);
        if (text(body, "name") != null) wf.setName(text(body, "name"));
        if (wf.getName() == null) throw bad("Name is required.");
        if (body.containsKey("requestType") || wf.getRequestType() == null) wf.setRequestType(requestType(text(body, "requestType")));
        if (body.containsKey("unitId")) {
            Long unit = longVal(body, "unitId");
            if (unit != null) support.ownUnit(orgId, unit);
            wf.setUnitId(unit);
        }
        if (body.containsKey("active")) wf.setActive(Boolean.parseBoolean(String.valueOf(body.get("active"))));
        boolean clash = workflowRepository.findByOrgIdOrderByRequestTypeAscIdAsc(orgId).stream()
                .anyMatch(o -> !o.getId().equals(wf.getId()) && o.isActive() && wf.isActive()
                        && o.getRequestType() == wf.getRequestType() && Objects.equals(o.getUnitId(), wf.getUnitId()));
        if (clash) throw conflict("An active workflow for this request type and unit already exists.");
        if (body.containsKey("steps")) {
            List<Map<String, Object>> steps = (List<Map<String, Object>>) body.get("steps");
            if (steps == null || steps.isEmpty()) throw bad("Add at least one approval level.");
            if (steps.size() > 10) throw bad("At most 10 approval levels.");
            wf.getSteps().clear();
            int level = 1;
            for (Map<String, Object> s : steps) {
                ApprovalStep step = new ApprovalStep();
                step.setWorkflow(wf);
                step.setLevel(level++);
                try {
                    step.setApproverType(ApproverType.valueOf(String.valueOf(s.get("approverType")).toUpperCase()));
                } catch (IllegalArgumentException e) {
                    throw bad("Unknown approver type: " + s.get("approverType"));
                }
                if (step.getApproverType() == ApproverType.SPECIFIC_USER) {
                    Long uid = longVal(s, "approverUserId");
                    if (uid == null) throw bad("Choose the person for level " + step.getLevel() + ".");
                    support.ownUser(uid);
                    step.setApproverUserId(uid);
                }
                if (step.getApproverType() == ApproverType.UNIT_TYPE_HEAD) {
                    String t = text(s, "unitType");
                    try {
                        step.setUnitType(OrgUnitType.valueOf(String.valueOf(t).toUpperCase()).name());
                    } catch (IllegalArgumentException e) {
                        throw bad("Choose the unit type for level " + step.getLevel() + ".");
                    }
                }
                wf.getSteps().add(step);
            }
        }
        if (wf.getSteps().isEmpty()) throw bad("Add at least one approval level.");
        ApprovalWorkflow saved = workflowRepository.save(wf);
        support.log(orgId, "WORKFLOW", saved.getId(), id == null ? "CREATE" : "UPDATE", body);
        return list();
    }

    @Transactional
    public void delete(Long id) {
        User me = support.require(PERM_WORKFLOWS);
        String orgId = me.getOrganization().getId();
        ApprovalWorkflow wf = workflowRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Workflow not found."));
        workflowRepository.delete(wf);
        support.log(orgId, "WORKFLOW", id, "DELETE", Map.of("name", wf.getName()));
    }

    // ------------------------------------------------------------------ delegations

    public List<Map<String, Object>> delegations() {
        String orgId = support.orgId();
        Map<Long, String> names = new HashMap<>();
        userRepository.findByOrganization_IdOrderByIdDesc(orgId).forEach(u ->
                names.put(u.getId(), Optional.ofNullable(u.getFullName()).orElse(u.getLoginId())));
        LocalDate today = LocalDate.now();
        return delegationRepository.findByOrgIdOrderByStartDateDesc(orgId).stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("delegatorId", d.getDelegatorId());
            m.put("delegatorName", names.get(d.getDelegatorId()));
            m.put("delegateId", d.getDelegateId());
            m.put("delegateName", names.get(d.getDelegateId()));
            m.put("startDate", d.getStartDate());
            m.put("endDate", d.getEndDate());
            m.put("requestType", d.getRequestType() == null ? null : d.getRequestType().name());
            m.put("reason", d.getReason());
            m.put("active", d.isActive());
            m.put("inEffect", d.isActive() && !today.isBefore(d.getStartDate()) && !today.isAfter(d.getEndDate()));
            return m;
        }).toList();
    }

    /**
     * Body: delegatorId (default: me), delegateId, startDate, endDate, requestType (optional), reason.
     * Anyone may delegate their own approvals; delegating for someone else needs the workflows permission.
     */
    @Transactional
    public List<Map<String, Object>> saveDelegation(Long id, Map<String, Object> body) {
        User me = support.me();
        String orgId = me.getOrganization().getId();
        ApprovalDelegation d = id == null ? new ApprovalDelegation() : delegationRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> notFound("Delegation not found."));
        Long delegator = Optional.ofNullable(longVal(body, "delegatorId")).orElse(id == null ? me.getId() : d.getDelegatorId());
        if (!delegator.equals(me.getId()) || (id != null && !d.getDelegatorId().equals(me.getId()))) {
            support.require(PERM_WORKFLOWS);
        }
        support.ownUser(delegator);
        Long delegate = Optional.ofNullable(longVal(body, "delegateId")).orElse(d.getDelegateId());
        if (delegate == null) throw bad("Choose who approves instead.");
        if (delegate.equals(delegator)) throw bad("Choose someone else.");
        support.ownUser(delegate);
        LocalDate start = body.get("startDate") != null ? LocalDate.parse(body.get("startDate").toString().substring(0, 10)) : d.getStartDate();
        LocalDate end = body.get("endDate") != null ? LocalDate.parse(body.get("endDate").toString().substring(0, 10)) : d.getEndDate();
        if (start == null || end == null) throw bad("Start and end dates are required.");
        if (end.isBefore(start)) throw bad("The end date is before the start date.");
        d.setOrgId(orgId);
        d.setDelegatorId(delegator);
        d.setDelegateId(delegate);
        d.setStartDate(start);
        d.setEndDate(end);
        if (body.containsKey("requestType")) {
            String t = text(body, "requestType");
            d.setRequestType(t == null ? null : requestType(t));
        }
        if (body.containsKey("reason")) d.setReason(text(body, "reason"));
        if (body.containsKey("active")) d.setActive(Boolean.parseBoolean(String.valueOf(body.get("active"))));
        d = delegationRepository.save(d);
        support.log(orgId, "DELEGATION", d.getId(), id == null ? "CREATE" : "UPDATE", body);
        return delegations();
    }

    @Transactional
    public void deleteDelegation(Long id) {
        User me = support.me();
        String orgId = me.getOrganization().getId();
        ApprovalDelegation d = delegationRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Delegation not found."));
        if (!d.getDelegatorId().equals(me.getId())) support.require(PERM_WORKFLOWS);
        delegationRepository.delete(d);
        support.log(orgId, "DELEGATION", id, "DELETE", null);
    }

    public static RequestType requestType(String t) {
        try {
            return RequestType.valueOf(String.valueOf(t).toUpperCase());
        } catch (IllegalArgumentException e) {
            throw bad("Request type must be LEAVE, OVERTIME, ATTENDANCE or HR_REQUEST.");
        }
    }
}
