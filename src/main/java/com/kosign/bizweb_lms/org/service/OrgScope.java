package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.employee.model.CompanyRole;
import com.kosign.bizweb_lms.employee.model.CompanyRole.DataScope;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;

/**
 * The part of the company a signed-in user may see, from their role's scope:
 * COMPANY (everyone), UNIT_TREE (units they head or belong to and all below, plus their reports),
 * OWN_UNIT (their unit and direct reports) or SELF.
 */
@Service
@RequiredArgsConstructor
public class OrgScope {

    private final OrgSupport support;
    private final RoleService roleService;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;

    /** A user's reach: null user ids means everyone in the company. */
    public record Reach(DataScope scope, Set<Long> userIds, Set<Long> unitIds) {
        public boolean everyone() {
            return userIds == null;
        }

        public boolean seesUser(Long id) {
            return userIds == null || userIds.contains(id);
        }

        public boolean seesUnit(Long id) {
            return unitIds == null || (id != null && unitIds.contains(id));
        }
    }

    @Transactional(readOnly = true)
    public Reach reachOf(User me) {
        DataScope scope = scopeOf(me);
        if (scope == DataScope.COMPANY) return new Reach(scope, null, null);
        String orgId = me.getOrganization().getId();
        Set<Long> users = new HashSet<>(Set.of(me.getId()));
        Set<Long> units = new HashSet<>();
        if (scope == DataScope.SELF) return new Reach(scope, users, units);

        OrgSupport.Tree tree = support.tree(orgId);
        Long own = me.getDepartment() == null ? null : me.getDepartment().getId();
        List<Long> headed = tree.units.stream().filter(d -> me.getId().equals(d.getHeadUserId())).map(d -> d.getId()).toList();
        if (scope == DataScope.UNIT_TREE) {
            if (headed.isEmpty() && own != null) units.addAll(tree.subtree(own));
            for (Long h : headed) units.addAll(tree.subtree(h));
        } else {
            if (own != null) units.add(own);
            units.addAll(headed);
        }
        for (User u : userRepository.findByOrganization_IdOrderByIdDesc(orgId)) {
            if (u.getDepartment() != null && units.contains(u.getDepartment().getId())) users.add(u.getId());
        }
        // people who report to me (level-1), and for UNIT_TREE their reports too
        Map<Long, List<Long>> reportsOf = new HashMap<>();
        jdbc.query("SELECT um.user_id, um.manager_id FROM user_manager um JOIN users u ON u.id = um.user_id "
                        + "WHERE u.organization_id = ? AND COALESCE(um.manager_level, 1) = 1 AND um.enabled = true",
                rs -> {
                    reportsOf.computeIfAbsent(rs.getLong(2), k -> new ArrayList<>()).add(rs.getLong(1));
                }, orgId);
        Deque<Long> todo = new ArrayDeque<>(List.of(me.getId()));
        Set<Long> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            Long m = todo.poll();
            if (!seen.add(m)) continue;
            for (Long r : reportsOf.getOrDefault(m, List.of())) {
                users.add(r);
                if (scope == DataScope.UNIT_TREE) todo.add(r);
            }
        }
        return new Reach(scope, users, units);
    }

    /** The signed-in user's reach. */
    public Reach mine() {
        return reachOf(support.me());
    }

    public DataScope scopeOf(User me) {
        if (me.getRoles() != null && me.getRoles().contains(Role.HR_ADMIN)) {
            CompanyRole r = roleService.roleOf(me);
            return r == null || r.getDataScope() == null ? DataScope.COMPANY : r.getDataScope();
        }
        CompanyRole r = roleService.roleOf(me);
        if (r != null) return r.effectiveScope();
        if (me.getRoles() != null && me.getRoles().contains(Role.CEO)) return DataScope.COMPANY;
        if (me.getRoles() != null && me.getRoles().contains(Role.MANAGER_ADMIN)) return DataScope.UNIT_TREE;
        return DataScope.SELF;
    }

    /** Keeps the items whose user the signed-in user may see. */
    public <T> List<T> filter(List<T> items, Function<T, Long> userIdOf) {
        Reach reach = mine();
        if (reach.everyone() || items == null) return items;
        return items.stream().filter(i -> reach.seesUser(userIdOf.apply(i))).toList();
    }

    /** 403 unless the signed-in user may see this employee. */
    public void requireSees(Long userId) {
        if (!mine().seesUser(userId)) throw new com.kosign.bizweb_lms.common.exception.AuthException(
                org.springframework.http.HttpStatus.FORBIDDEN, "This employee is outside your part of the organization.");
    }
}
