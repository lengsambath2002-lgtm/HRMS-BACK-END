package com.lsb.hrms.common.security;

import com.lsb.hrms.employee.model.Role;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AdminAccessPolicyTest {

    private static String deny(String uri, String method, Set<Role> roles, Set<String> perms) {
        return AdminAccessPolicy.deny(uri, method, roles, () -> perms);
    }

    private static final Set<String> CEO_DEFAULT = Set.of("leave.manage", "overtime.manage", "attendance.manage");

    @Test
    void hrAdminMayUseEveryAdminArea() {
        Set<Role> hr = Set.of(Role.HR_ADMIN);
        assertNull(deny("/api/admin/user_management/update/user/a/role/HR_ADMIN", "PUT", hr, null));
        assertNull(deny("/api/admin/salary-import/upload", "POST", hr, null));
        assertNull(deny("/api/team/leave-requests", "GET", hr, null));
        assertNull(deny("/api/team/overtime-requests/1/status/ACCEPTED", "PUT", hr, null));
        assertNull(deny("/api/admin/leave-requests/1", "DELETE", hr, null));
    }

    @Test
    void ceoCannotUseAdminAreasWithoutThePermission() {
        Set<Role> ceo = Set.of(Role.CEO);
        // the hole: giving someone HR_ADMIN
        assertNotNull(deny("/api/admin/user_management/update/user/a/role/HR_ADMIN", "PUT", ceo, CEO_DEFAULT));
        assertNotNull(deny("/api/admin/leave_balance/delete/leave_balance", "DELETE", ceo, CEO_DEFAULT));
        assertNotNull(deny("/api/admin/salary-import/upload", "POST", ceo, Set.of("employees.manage")));
        // granted areas open up
        assertNull(deny("/api/admin/employees/x", "GET", ceo, Set.of("employees.manage")));
        // the old "devices.manage" permission no longer opens anything
        assertNotNull(deny("/api/admin/device-management/x", "GET", ceo, Set.of("devices.manage")));
        assertNull(deny("/api/admin/user_management/x/role/USER", "PUT", ceo, Set.of("roles.manage")));
        assertNotNull(deny("/api/admin/user_management/x/role/USER", "PUT", ceo, Set.of("users.manage")));
        // approvals with the default permissions
        assertNull(deny("/api/team/leave-requests", "GET", ceo, CEO_DEFAULT));
        // deleting requests is HR only
        assertNotNull(deny("/api/admin/leave-requests/1", "DELETE", ceo, CEO_DEFAULT));
        assertNotNull(deny("/api/admin/overtime-requests/1", "DELETE", ceo, CEO_DEFAULT));
    }

    @Test
    void roleLessAccountsGetNothing() {
        Set<Role> none = Set.of();
        assertNotNull(deny("/api/admin/employees", "GET", none, null));
        assertNotNull(deny("/api/team/leave-requests", "GET", none, null));
        assertNotNull(deny("/api/team/attendance/ledger", "GET", none, null));
    }

    @Test
    void employeesKeepTheirOldAccess() {
        Set<Role> user = Set.of(Role.USER);
        assertNull(deny("/api/admin/announcements", "GET", user, null));
        assertNotNull(deny("/api/admin/announcements", "POST", user, null));
        assertNotNull(deny("/api/admin/leave_balance/x", "GET", user, Set.of("leave.policy")));
        assertNotNull(deny("/api/team/leave-requests", "GET", user, CEO_DEFAULT));
        assertNull(deny("/api/admin/org/units", "GET", user, null)); // the org module checks itself
        assertNull(deny("/api/leave/request", "POST", user, null));
        assertNull(deny("/api/v1/checkin", "POST", user, null));
    }

    @Test
    void managersNeedTheAreaPermissionForApprovals() {
        Set<Role> mgr = Set.of(Role.MANAGER_ADMIN);
        assertNull(deny("/api/team/leave-requests/1,2/status/ACCEPTED", "PUT", mgr, Set.of("leave.manage")));
        assertNotNull(deny("/api/team/attendance/ledger", "GET", mgr, Set.of("leave.manage")));
        assertNotNull(deny("/api/team/something-else", "GET", mgr, Set.of("leave.manage", "overtime.manage", "attendance.manage")));
        assertNull(deny("/api/team/overtime-requests", "GET", mgr, null)); // no company role: built-in defaults
        // removing users is user management, not an approval
        assertNotNull(deny("/api/admin/user_management/users/someone/remove", "PUT", mgr, Set.of("leave.manage")));
        assertNotNull(deny("/api/admin/user_management/users/someone/remove", "PUT", mgr, null));
        assertNotNull(deny("/api/admin/employees", "GET", mgr, Set.of("leave.manage")));
        // HR may use every team area
        assertNull(deny("/api/team/attendance/details", "GET", Set.of(Role.HR_ADMIN), null));
    }
}
