package com.lsb.hrms.summary.service;

import com.lsb.hrms.attendance.service.AttendanceReportService;
import com.lsb.hrms.auth.service.AccountAdminService;
import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.checkin.service.CheckInService;
import com.lsb.hrms.common.security.ApiAccess;
import com.lsb.hrms.common.util.DateRanges;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.service.ManageUserSevice;
import com.lsb.hrms.employee.service.ProfileService;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.leave.service.LeaveQueryService;
import com.lsb.hrms.notification.service.AnnouncementService;
import com.lsb.hrms.overtime.service.OvertimeBalanceService;
import com.lsb.hrms.overtime.service.OvertimeQueryService;
import com.lsb.hrms.platform.service.BrandingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import static com.lsb.hrms.common.response.Parts.part;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Merged reads for the web app: several existing endpoints answered in one call. Every part calls the
 * same service method as its own endpoint, so the payloads are identical, and keeps that endpoint's
 * permission rule. A part the caller may not see, or that fails, is null; the rest still comes back.
 * <p>
 * Deliberately not @Transactional: each part runs in its own transaction, so one failing part cannot
 * mark a shared transaction rollback-only and fail the others.
 */
@Service
@RequiredArgsConstructor
public class MeOverviewService {

    private final ApiAccess apiAccess;
    private final UserService userService;
    private final AccountAdminService accountAdminService;
    private final ProfileService profileService;
    private final LeaveQueryService leaveQueryService;
    private final OvertimeQueryService overtimeQueryService;
    private final LocalAuthService localAuthService;
    private final RoleService roleService;
    private final BrandingService brandingService;
    private final ManageUserSevice manageUserSevice;
    private final CheckInService checkInService;
    private final SummaryService summaryService;
    private final OvertimeBalanceService overtimeBalanceService;
    private final AttendanceReportService attendanceReportService;
    private final AnnouncementService announcementService;
    private final com.lsb.hrms.board.service.BoardService boardService;
    private final com.lsb.hrms.request.service.FormRequestService formRequestService;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    /** Date ranges for the leave and overtime badge counts; null fields take the sidebar's defaults. */
    public record BadgeRanges(LocalDate leaveStart, LocalDate leaveEnd, LocalDate overtimeStart, LocalDate overtimeEnd) {
        public static BadgeRanges defaults() {
            return new BadgeRanges(null, null, null, null);
        }
    }

    /** Parameters of GET /v1/me/home; null fields take the dashboard's defaults. */
    public record HomeParams(Integer year, Integer month, Integer monthYear, LocalDate teamFrom, LocalDate teamTo,
                             String dvsnCd, LocalDate penaltyFrom, LocalDate penaltyTo) {
    }

    // ------------------------------------------------------------ badges

    /**
     * {pendingSignups, lockedAccounts, pendingProfileChanges, pendingLeave, pendingOvertime}.
     * The first three are for HR admins only (null otherwise), as in GET /v1/auth/badge-counts.
     * pendingLeave / pendingOvertime equal total_count of GET /team/leave-requests and
     * /team/overtime-requests for the same range (null when those would refuse the caller).
     */
    public Map<String, Long> badgeCounts(BadgeRanges ranges) {
        BadgeRanges r = ranges == null ? BadgeRanges.defaults() : ranges;
        LocalDate today = LocalDate.now();
        Map<String, Long> m = new LinkedHashMap<>();
        boolean hr = isHrAdmin();
        Map<String, Long> accounts = hr ? part("pendingSignups/lockedAccounts", accountAdminService::accountCounts) : null;
        m.put("pendingSignups", accounts == null ? null : accounts.get("pendingSignups"));
        m.put("lockedAccounts", accounts == null ? null : accounts.get("lockedAccounts"));
        m.put("pendingProfileChanges", hr ? part("pendingProfileChanges", profileService::pendingCount) : null);

        // sidebar defaults: leave one month back to one month ahead, overtime one month back to today
        LocalDate leaveStart = r.leaveStart() != null ? r.leaveStart() : today.minusMonths(1);
        LocalDate leaveEnd = r.leaveEnd() != null ? r.leaveEnd() : today.plusMonths(1);
        LocalDate otStart = r.overtimeStart() != null ? r.overtimeStart() : today.minusMonths(1);
        LocalDate otEnd = r.overtimeEnd() != null ? r.overtimeEnd() : today;
        m.put("pendingLeave", part("pendingLeave", () -> apiAccess.allows("/team/leave-requests", "GET")
                ? leaveQueryService.pendingApprovalCount(leaveStart, leaveEnd) : null));
        m.put("pendingOvertime", part("pendingOvertime", () -> apiAccess.allows("/team/overtime-requests", "GET")
                ? overtimeQueryService.pendingApprovalCount(otStart, otEnd) : null));
        // request forms waiting for my decision (HR also: those nobody else approves)
        m.put("pendingForms", part("pendingForms", formRequestService::waitingForMe));
        Map<String, Long> board = part("boardUnread", () -> boardService.myCounts());
        m.put("boardUnread", board == null ? null : board.get("unread"));
        m.put("boardToConfirm", board == null ? null : board.get("toConfirm"));
        return m;
    }

    // --------------------------------------------------------- bootstrap

    /** What the app shell loads on every page; each field is the payload of the endpoint named in the docs. */
    public Map<String, Object> bootstrap(String token, BadgeRanges ranges) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("session", json("session", () -> localAuthService.currentSession(token)));        // GET /v1/session
        m.put("user", json("user", userService::getLoggedInUser));                                 // GET /summary/logInUser
        m.put("access", json("access", roleService::myAccess));                                    // GET /v1/me/access
        m.put("branding", json("branding", brandingService::current));                             // GET /v1/company/branding
        m.put("approvers", json("approvers", () -> manageUserSevice.getUserLogInWithManagersDto("LEAVE"))); // GET /summary/getManagerApprover
        m.put("checkinToday", json("checkinToday", checkInService::myStatus));                     // GET /v1/checkin/me
        m.put("badges", json("badges", () -> badgeCounts(ranges)));                               // GET /v1/me/badge-counts
        return m;
    }

    /**
     * Like {@link com.lsb.hrms.common.response.Parts#part}, but the value is also turned into plain
     * maps/lists with the app's ObjectMapper inside the try. Entities (the user) are serialized here, so a
     * lazy-load or serialization error leaves only this part null instead of failing the whole reply.
     */
    private Object json(String name, java.util.concurrent.Callable<?> f) {
        return part(name, () -> {
            Object v = f.call();
            return v == null ? null : objectMapper.convertValue(v, Object.class);
        });
    }

    // --------------------------------------------------------------- home

    /** The dashboard's data: {summary, overtimeBalance, penalty, checkinToday, announcements, teamLeave}. */
    public Map<String, Object> home(HomeParams p) {
        LocalDate today = LocalDate.now();
        int year = p.year() != null ? p.year() : today.getYear();
        int month = p.month() != null ? p.month() : today.getMonthValue();
        int balanceYear = p.monthYear() != null ? p.monthYear() : year;
        LocalDate penaltyFrom = p.penaltyFrom() != null ? p.penaltyFrom() : LocalDate.of(year, 1, 1);
        LocalDate penaltyTo = p.penaltyTo() != null ? p.penaltyTo() : LocalDate.of(year, 12, 31);
        LocalDate teamFrom = p.teamFrom() != null ? p.teamFrom() : today;
        LocalDate teamTo = p.teamTo() != null ? p.teamTo() : teamFrom;
        String dvsn = p.dvsnCd() == null ? "" : p.dvsnCd();
        // checked on the effective ranges (after defaults), so e.g. a lone penaltyFrom far back is refused too (400)
        DateRanges.requireValid(teamFrom, teamTo, "from", "to");
        DateRanges.requireValid(penaltyFrom, penaltyTo, "penaltyFrom", "penaltyTo");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("summary", part("summary", () -> summaryService.getSummaryByUser(year)));                         // GET /summary?year
        m.put("overtimeBalance", part("overtimeBalance",
                () -> overtimeBalanceService.getOvertimeBalanceByMonthYear(month, balanceYear)));              // GET /summary/overtime_balance
        m.put("penalty", part("penalty", () -> attendanceReportService.getAttendancePenalty(penaltyFrom, penaltyTo))); // GET /summary/attendance-penalty
        m.put("checkinToday", part("checkinToday", checkInService::myStatus));                                    // GET /v1/checkin/me
        m.put("announcements", part("announcements", () -> hrOnly()
                ? announcementService.getAllAnnouncements()        // GET /admin/announcements/all (HR admin, not manager)
                : announcementService.getActiveAnnouncements()));  // GET /summary/announcements/all
        m.put("teamLeave", part("teamLeave", () -> leaveQueryService.getAllLeavesInTimeframe(teamFrom, teamTo, dvsn))); // GET /leave/get/all/leave/team/calendar
        return m;
    }

    // ------------------------------------------------------------ helpers

    private boolean isHrAdmin() {
        Set<Role> roles = roles();
        return roles.contains(Role.HR_ADMIN);
    }

    /** Same rule as the dashboard's announcement widget: HR admins who are not managers see every announcement. */
    private boolean hrOnly() {
        Set<Role> roles = roles();
        return roles.contains(Role.HR_ADMIN) && !roles.contains(Role.MANAGER_ADMIN);
    }

    private Set<Role> roles() {
        try {
            User me = userService.getLoggedInUser();
            return me != null && me.getRoles() != null ? me.getRoles() : Set.of();
        } catch (RuntimeException e) {
            return Set.of();
        }
    }
}
