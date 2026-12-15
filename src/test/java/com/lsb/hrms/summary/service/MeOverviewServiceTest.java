package com.lsb.hrms.summary.service;

import com.lsb.hrms.attendance.service.AttendanceReportService;
import com.lsb.hrms.auth.service.AccountAdminService;
import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.checkin.service.CheckInService;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.security.ApiAccess;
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
import com.lsb.hrms.summary.service.MeOverviewService.BadgeRanges;
import com.lsb.hrms.summary.service.MeOverviewService.HomeParams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeOverviewServiceTest {

    @Mock
    com.lsb.hrms.request.service.FormRequestService formRequestService;

    @Mock ApiAccess apiAccess;
    @Mock UserService userService;
    @Mock AccountAdminService accountAdminService;
    @Mock ProfileService profileService;
    @Mock LeaveQueryService leaveQueryService;
    @Mock OvertimeQueryService overtimeQueryService;
    @Mock LocalAuthService localAuthService;
    @Mock RoleService roleService;
    @Mock BrandingService brandingService;
    @Mock ManageUserSevice manageUserSevice;
    @Mock CheckInService checkInService;
    @Mock SummaryService summaryService;
    @Mock OvertimeBalanceService overtimeBalanceService;
    @Mock AttendanceReportService attendanceReportService;
    @Mock AnnouncementService announcementService;
    @Mock com.lsb.hrms.board.service.BoardService boardService;
    @Spy ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    @InjectMocks MeOverviewService service;

    private static User user(Role... roles) {
        User u = new User();
        u.setRoles(Set.of(roles));
        return u;
    }

    @Test
    void employeeGetsNoHrCountsAndNoApprovalCounts() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.USER));
        when(apiAccess.allows(anyString(), eq("GET"))).thenReturn(false);

        Map<String, Long> m = service.badgeCounts(BadgeRanges.defaults());

        assertThat(m).containsOnlyKeys("pendingSignups", "lockedAccounts", "pendingProfileChanges", "pendingLeave", "pendingOvertime",
                "pendingForms", "boardUnread", "boardToConfirm");
        // request forms are counted for everyone (anyone can be an approver of one); the rest is null
        assertThat(m.get("pendingForms")).isZero();
        assertThat(m.entrySet()).filteredOn(e -> !e.getKey().equals("pendingForms")).allMatch(e -> e.getValue() == null);
        verifyNoInteractions(accountAdminService, profileService, leaveQueryService, overtimeQueryService);
    }

    @Test
    void hrGetsAllCountsWithTheSidebarDefaultRanges() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.HR_ADMIN));
        when(accountAdminService.accountCounts()).thenReturn(Map.of("pendingSignups", 2L, "lockedAccounts", 1L));
        when(profileService.pendingCount()).thenReturn(4L);
        when(apiAccess.allows(anyString(), eq("GET"))).thenReturn(true);
        LocalDate today = LocalDate.now();
        when(leaveQueryService.pendingApprovalCount(today.minusMonths(1), today.plusMonths(1))).thenReturn(5L);
        when(overtimeQueryService.pendingApprovalCount(today.minusMonths(1), today)).thenReturn(6L);

        Map<String, Long> m = service.badgeCounts(null);

        assertThat(m).containsEntry("pendingSignups", 2L).containsEntry("lockedAccounts", 1L)
                .containsEntry("pendingProfileChanges", 4L).containsEntry("pendingLeave", 5L).containsEntry("pendingOvertime", 6L);
    }

    @Test
    void managerWithoutOvertimePermissionGetsLeaveCountOnly() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.MANAGER_ADMIN));
        when(apiAccess.allows("/team/leave-requests", "GET")).thenReturn(true);
        when(apiAccess.allows("/team/overtime-requests", "GET")).thenReturn(false);
        LocalDate a = LocalDate.of(2026, 11, 1), b = LocalDate.of(2026, 12, 31);
        when(leaveQueryService.pendingApprovalCount(a, b)).thenReturn(3L);

        Map<String, Long> m = service.badgeCounts(new BadgeRanges(a, b, null, null));

        assertThat(m.get("pendingLeave")).isEqualTo(3L);
        assertThat(m.get("pendingOvertime")).isNull();
        assertThat(m.get("pendingSignups")).isNull();
        verifyNoInteractions(overtimeQueryService, accountAdminService);
    }

    @Test
    void bootstrapLeavesOutAFailingPartAndKeepsTheRest() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.USER));
        when(localAuthService.currentSession("tok")).thenReturn(Map.of("userId", "me"));
        when(roleService.myAccess()).thenReturn(Map.of("permissions", List.of()));
        when(brandingService.current()).thenThrow(new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
        when(checkInService.myStatus()).thenReturn(Map.of("today", List.of()));

        Map<String, Object> m = service.bootstrap("tok", BadgeRanges.defaults());

        assertThat(m).containsOnlyKeys("session", "user", "access", "branding", "approvers", "checkinToday", "badges");
        assertThat(m.get("session")).isEqualTo(Map.of("userId", "me"));
        assertThat(m.get("branding")).isNull();
        assertThat(m.get("checkinToday")).isEqualTo(Map.of("today", List.of()));
        assertThat(m.get("badges")).isInstanceOf(Map.class);
        verify(manageUserSevice).getUserLogInWithManagersDto("LEAVE");
    }

    @Test
    void homeUsesTheDashboardDefaultsAndTheHrAnnouncementRule() throws Exception {
        when(userService.getLoggedInUser()).thenReturn(user(Role.HR_ADMIN));
        int year = LocalDate.now().getYear();

        Map<String, Object> m = service.home(new HomeParams(2025, 3, null, null, null, null, null, null));

        assertThat(m).containsOnlyKeys("summary", "overtimeBalance", "penalty", "checkinToday", "announcements", "teamLeave");
        verify(summaryService).getSummaryByUser(2025);
        verify(overtimeBalanceService).getOvertimeBalanceByMonthYear(3, 2025);
        verify(attendanceReportService).getAttendancePenalty(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31));
        verify(announcementService).getAllAnnouncements();
        verify(announcementService, never()).getActiveAnnouncements();
        verify(leaveQueryService).getAllLeavesInTimeframe(LocalDate.now(), LocalDate.now(), "");
        assertThat(year).isPositive();
    }

    @Test
    void bootstrapUserLeavesOutInternalFieldsAndAnotherEmployeesRecord() {
        User editor = user(Role.HR_ADMIN);
        editor.setPhone("012 345 678");
        User me = user(Role.USER);
        me.setLoginId("me");
        me.setCodeExpiration(java.time.LocalDateTime.now());
        me.setUpdatedBy(editor);
        when(userService.getLoggedInUser()).thenReturn(me);

        Map<String, Object> m = service.bootstrap("tok", BadgeRanges.defaults());

        assertThat(m.get("user")).isInstanceOf(Map.class);
        @SuppressWarnings("unchecked") Map<String, Object> u = (Map<String, Object>) m.get("user");
        assertThat(u).containsEntry("loginId", "me").doesNotContainKeys("codeExpiration", "updatedBy");
    }

    @Test
    void bootstrapNullsOnlyThePartThatCannotBeSerialized() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.USER));
        when(roleService.myAccess()).thenReturn(Map.of("bad", new Object())); // no properties: Jackson fails on it
        when(checkInService.myStatus()).thenReturn(Map.of("today", List.of()));

        Map<String, Object> m = service.bootstrap("tok", BadgeRanges.defaults());

        assertThat(m.get("access")).isNull();
        assertThat(m.get("user")).isNotNull();
        assertThat(m.get("checkinToday")).isEqualTo(Map.of("today", List.of()));
    }

    @Test
    void homeRefusesRangesOverOneYear() {
        assertThatThrownBy(() -> service.home(new HomeParams(2026, null, null,
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 2), null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        // a lone penaltyFrom far back is checked against the default end (31 Dec of the year)
        assertThatThrownBy(() -> service.home(new HomeParams(2026, null, null, null, null, null,
                LocalDate.of(2020, 1, 1), null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(attendanceReportService, leaveQueryService);
    }

    @Test
    void homeShowsActiveAnnouncementsToManagers() {
        when(userService.getLoggedInUser()).thenReturn(user(Role.HR_ADMIN, Role.MANAGER_ADMIN));

        service.home(new HomeParams(null, null, null, null, null, null, null, null));

        verify(announcementService).getActiveAnnouncements();
        verify(announcementService, never()).getAllAnnouncements();
    }
}
