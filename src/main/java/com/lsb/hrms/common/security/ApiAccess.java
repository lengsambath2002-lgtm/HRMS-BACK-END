package com.lsb.hrms.common.security;

import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Asks {@link AdminAccessPolicy} whether the signed-in user could call another API path. Merged
 * endpoints (for example {@code GET /v1/me/badge-counts}) use it to leave out the parts whose own
 * endpoint would refuse the caller, with exactly the rule the request filter applies.
 */
@Component
@RequiredArgsConstructor
public class ApiAccess {

    private final UserService userService;
    private final RoleService roleService;

    /**
     * @param path   API path without the /api context path, e.g. {@code /team/leave-requests}
     * @param method HTTP method, e.g. GET
     */
    public boolean allows(String path, String method) {
        User me = userService.getLoggedInUser();
        if (me == null) return false;
        Set<Role> roles = me.getRoles() != null ? me.getRoles() : Set.of();
        String orgId = me.getOrganization() != null ? me.getOrganization().getId() : null;
        String loginId = me.getLoginId();
        return AdminAccessPolicy.deny("/api" + path, method, roles, () -> roleService.permissionsOf(loginId, orgId)) == null;
    }
}
