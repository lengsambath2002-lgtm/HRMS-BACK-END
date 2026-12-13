package com.kosign.bizweb_lms.org.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.OrgChangeLog;
import com.kosign.bizweb_lms.org.model.OrgUnitType;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrgChangeLogRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.*;

/** Shared helpers of the organization module: who is acting, permission checks, the unit tree, audit. */
@Component
@RequiredArgsConstructor
public class OrgSupport {

    public static final String PERM_ORG = "departments.manage";
    public static final String PERM_JOBS = "jobs.manage";
    public static final String PERM_EMPLOYEES = "employees.manage";
    public static final String PERM_WORKFLOWS = "workflows.manage";

    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final DepartmentRepository departmentRepository;
    private final OrgChangeLogRepository changeLogRepository;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    /** Signed-in user (any role) of a company. */
    public User me() {
        return currentCompany.user();
    }

    public String orgId() {
        return currentCompany.id();
    }

    /** Signed-in user, who must be HR or have the permission. */
    public User require(String permission) {
        return roleService.requirePermission(permission);
    }

    public User ownUser(Long userId) {
        return currentCompany.ownUser(userId);
    }

    public Department ownUnit(String orgId, Long unitId) {
        return departmentRepository.findByIdAndOrganization_Id(unitId, orgId)
                .orElseThrow(() -> notFound("Unit not found."));
    }

    public List<Department> units(String orgId) {
        return departmentRepository.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId);
    }

    /** The company's tree as maps (see {@link OrgTreeRules}). */
    public Tree tree(String orgId) {
        return new Tree(units(orgId));
    }

    public void log(String orgId, String entityType, Long entityId, String action, Object detail) {
        OrgChangeLog log = new OrgChangeLog();
        log.setOrgId(orgId);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        try {
            String text = detail == null ? null : (detail instanceof String s ? s : objectMapper.writeValueAsString(detail));
            log.setDetail(text != null && text.length() > 2000 ? text.substring(0, 2000) : text);
        } catch (Exception e) {
            log.setDetail(String.valueOf(detail));
        }
        try {
            log.setActorUserId(currentCompany.user().getId());
        } catch (Exception ignored) {
            // system change (startup, scheduled job)
        }
        changeLogRepository.save(log);
    }

    public static AuthException notFound(String message) {
        return new AuthException(HttpStatus.NOT_FOUND, message);
    }

    public static AuthException bad(String message) {
        return new AuthException(HttpStatus.BAD_REQUEST, message);
    }

    public static AuthException conflict(String message) {
        return new AuthException(HttpStatus.CONFLICT, message);
    }

    /** Read-only snapshot of a company's units. */
    public static final class Tree {
        public final List<Department> units;
        public final Map<Long, Department> byId = new LinkedHashMap<>();
        public final Map<Long, Long> parentOf = new HashMap<>();
        public final Map<Long, OrgUnitType> typeOf = new HashMap<>();
        public final Map<Long, Long> headOf = new HashMap<>();

        Tree(List<Department> units) {
            this.units = units;
            for (Department d : units) {
                byId.put(d.getId(), d);
                parentOf.put(d.getId(), d.getParentId());
                typeOf.put(d.getId(), d.getUnitTypeOrDefault());
                if (d.getHeadUserId() != null) headOf.put(d.getId(), d.getHeadUserId());
            }
        }

        public Long nearestHead(Long unitId, Long employeeId) {
            return OrgTreeRules.nearestHead(parentOf, headOf, unitId, employeeId);
        }

        public Set<Long> subtree(Long unitId) {
            return OrgTreeRules.subtree(parentOf, unitId);
        }

        /** Path from the top unit down to this unit, e.g. "Head Office / Finance / Payroll". */
        public String path(Long unitId) {
            if (unitId == null || !byId.containsKey(unitId)) return null;
            List<String> names = new ArrayList<>();
            names.add(byId.get(unitId).getName());
            for (Long a : OrgTreeRules.ancestors(parentOf, unitId)) {
                if (byId.containsKey(a)) names.add(0, byId.get(a).getName());
            }
            return String.join(" / ", names);
        }

        /** Nearest unit of the given type at or above this unit (e.g. the employee's Branch). */
        public Department nearestOfType(Long unitId, OrgUnitType type) {
            if (unitId == null) return null;
            if (typeOf.get(unitId) == type) return byId.get(unitId);
            for (Long a : OrgTreeRules.ancestors(parentOf, unitId)) {
                if (typeOf.get(a) == type) return byId.get(a);
            }
            return null;
        }
    }
}
