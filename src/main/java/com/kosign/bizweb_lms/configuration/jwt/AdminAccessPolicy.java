package com.kosign.bizweb_lms.configuration.jwt;

import com.kosign.bizweb_lms.model.status.Role;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Who may call the admin and approval APIs. An allow-list: a path is open only to the roles and
 * company-role permissions named here, so a new or custom role gets nothing until it is granted
 * (the old rule only blocked USER and MANAGER_ADMIN, which let CEO and role-less accounts through).
 *
 * <ul>
 *   <li>{@code /api/admin/org/**}: the organization module checks permission and scope itself.</li>
 *   <li>{@code GET /api/admin/announcements}: everyone signed in.</li>
 *   <li>other {@code /api/admin/<area>/**}: HR admins, or a company role with the area's permission
 *       ({@link #ADMIN_AREAS}); areas not listed are for HR admins only. Changing roles needs
 *       {@code roles.manage}.</li>
 *   <li>{@code /api/manager/admin/**}, {@code /api/new/manager/admin/**} (approvals): HR admins, or a
 *       manager/CEO role with the area's "manage" permission.</li>
 *   <li>other {@code /api/manager/**}, {@code /api/new/**}: managers and CEOs, not HR-only or employees.</li>
 * </ul>
 */
public final class AdminAccessPolicy {

    private AdminAccessPolicy() {
    }

    /** First path segment after /api/admin/ → permission that opens it to non-HR roles. */
    static final Map<String, String> ADMIN_AREAS = Map.ofEntries(
            Map.entry("leave_balance", "leave.policy"),
            Map.entry("overtime_balance", "overtime.policy"),
            Map.entry("month-working-days", "overtime.policy"),
            Map.entry("hourset", "attendance.policy"),
            Map.entry("WorkHour", "attendance.policy"),
            Map.entry("WorkHour_set", "attendance.policy"),
            Map.entry("attendances", "attendance.manage"),
            Map.entry("overtime", "overtime.manage"),
            Map.entry("device-management", "devices.manage"),
            Map.entry("employees", "employees.manage"),
            Map.entry("department", "departments.manage"),
            Map.entry("user_management", "users.manage"),
            Map.entry("manage-user", "users.manage"));

    /** First path segment after .../manager/admin/ → permission needed (null = any of the three). */
    static final Map<String, String> APPROVAL_AREAS = Map.of(
            "leave", "leave.manage",
            "overtime", "overtime.manage",
            "attendances", "attendance.manage");

    private static final Set<String> ANY_APPROVAL = Set.of("leave.manage", "overtime.manage", "attendance.manage");

    /**
     * Null when the request may go on, otherwise the reason it is refused (403).
     *
     * @param uri         request URI including the /api context path
     * @param roles       the user's base roles (never null)
     * @param permissions the user's company-role permissions; called only when needed. Null means the
     *                    user has no company role.
     */
    public static String deny(String uri, String method, Set<Role> roles, Supplier<Set<String>> permissions) {
        boolean hr = roles.contains(Role.HR_ADMIN);
        boolean managerLike = roles.contains(Role.MANAGER_ADMIN) || roles.contains(Role.CEO);

        if (uri.startsWith("/api/admin/") || uri.equals("/api/admin")) {
            String rest = uri.length() > "/api/admin/".length() ? uri.substring("/api/admin/".length()) : "";
            String area = firstSegment(rest);
            if (area.equals("org")) return null;
            if (area.equals("announcements") && "GET".equalsIgnoreCase(method)) return null;
            if (hr) return null;
            // Changing someone's role is role management, whatever the area.
            String needed = rest.contains("/role/") || rest.endsWith("/role") ? "roles.manage" : ADMIN_AREAS.get(area);
            if (needed == null) return "Access Denied: HR admins only";
            if (roles.contains(Role.USER) && !managerLike) return "Access Denied";
            Set<String> p = permissions.get();
            return p != null && p.contains(needed) ? null : "Access Denied: needs permission " + needed;
        }

        String approvals = null;
        if (uri.startsWith("/api/manager/admin/")) approvals = uri.substring("/api/manager/admin/".length());
        else if (uri.startsWith("/api/new/manager/admin/")) approvals = uri.substring("/api/new/manager/admin/".length());
        if (approvals != null) {
            if (hr) return null;
            if (!managerLike) return "Access Denied";
            Set<String> p = permissions.get();
            if (p == null) return null; // manager/CEO without a company role: the built-in defaults apply
            String needed = APPROVAL_AREAS.get(firstSegment(approvals));
            boolean ok = needed == null ? p.stream().anyMatch(ANY_APPROVAL::contains) : p.contains(needed);
            return ok ? null : "Access Denied: needs permission " + (needed == null ? "to manage requests" : needed);
        }

        if (uri.startsWith("/api/manager") || uri.startsWith("/api/new")) {
            return managerLike ? null : "Access Denied";
        }
        return null;
    }

    private static String firstSegment(String path) {
        int i = path.indexOf('/');
        return i < 0 ? path : path.substring(0, i);
    }
}
