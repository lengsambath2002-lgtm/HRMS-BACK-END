package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.model.OrgUnitType;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.org.repository.JobLevelRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Brings existing companies onto the organization model at startup. Safe to run every time:
 * <ol>
 *   <li>units get a type (Department), active flag and order where missing;</li>
 *   <li>the old text link {@code parent_department_code} becomes the real parent link;</li>
 *   <li>companies get default job levels, career grades and organization roles (once);</li>
 *   <li>every employee without an assignment gets a starting one (free-text positions become job positions).</li>
 * </ol>
 */
@Component
@Order(110)
@RequiredArgsConstructor
public class OrgBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OrgBootstrap.class);

    private final OrganizationRepository organizationRepository;
    private final DepartmentRepository departmentRepository;
    private final JobLevelRepository levelRepository;
    private final JobCatalogService jobCatalogService;
    private final AssignmentService assignmentService;
    private final RoleService roleService;
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbc.update("UPDATE department SET unit_type = 'DEPARTMENT' WHERE unit_type IS NULL");
            jdbc.update("UPDATE department SET active = true WHERE active IS NULL");
            jdbc.update("UPDATE department SET sort_order = 0 WHERE sort_order IS NULL");
        } catch (Exception e) {
            log.warn("Organization units: defaults not set: {}", e.getMessage());
        }
        for (Organization org : organizationRepository.findAll()) {
            try {
                migrate(org.getId());
            } catch (Exception e) {
                log.warn("Organization setup for company {} failed: {}", org.getId(), e.getMessage());
            }
        }
    }

    void migrate(String orgId) {
        int linked = linkParents(orgId);
        if (!levelRepository.existsByOrgId(orgId)) {
            jobCatalogService.ensureDefaults(orgId);
            int roles = roleService.ensureOrganizationRoles(orgId);
            log.info("Company {}: job levels, career grades and {} organization role(s) added", orgId, roles);
        }
        int assigned = assignmentService.backfill(orgId);
        if (linked > 0 || assigned > 0) {
            log.info("Company {}: {} unit parent link(s) set, {} starting assignment(s) added", orgId, linked, assigned);
        }
    }

    /** Sets parent_id from parent_department_code where it is still empty (skipping loops and bad codes). */
    private int linkParents(String orgId) {
        List<Department> units = departmentRepository.findByOrganization_IdOrderBySortOrderAscNameAsc(orgId);
        Map<String, Department> byCode = new HashMap<>();
        for (Department d : units) if (d.getDepartmentCode() != null) byCode.putIfAbsent(d.getDepartmentCode().trim(), d);
        Map<Long, Long> parentOf = new HashMap<>();
        Map<Long, OrgUnitType> typeOf = new HashMap<>();
        for (Department d : units) {
            parentOf.put(d.getId(), d.getParentId());
            typeOf.put(d.getId(), d.getUnitTypeOrDefault());
        }
        int n = 0;
        for (Department d : units) {
            if (d.getParentId() != null || d.getParentDepartmentCode() == null || d.getParentDepartmentCode().isBlank()) continue;
            Department p = byCode.get(d.getParentDepartmentCode().trim());
            if (p == null || p.getId().equals(d.getId())) continue;
            if (OrgTreeRules.whyNotMove(parentOf, typeOf, d.getId(), p.getId()) != null) continue;
            d.setParent(p);
            parentOf.put(d.getId(), p.getId());
            departmentRepository.save(d);
            n++;
        }
        return n;
    }
}
