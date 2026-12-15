package com.lsb.hrms.leave.service;

import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.leave.model.Leave;
import com.lsb.hrms.leave.model.LeaveStatus;
import com.lsb.hrms.leave.repository.LeaveRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** pendingApprovalCount must give what GET /team/leave-requests puts in total_count. */
@ExtendWith(MockitoExtension.class)
class LeavePendingCountTest {

    @Mock LeaveRepository leaveRepository;
    @Mock UserService userService;
    @Mock CurrentCompany currentCompany;
    @Mock LeaveRules leaveRules;
    @Mock LeaveResponses leaveResponses;
    @InjectMocks LeaveQueryService service;

    private static final LocalDate A = LocalDate.of(2026, 11, 13), B = LocalDate.of(2027, 1, 13);
    private static final List<LeaveStatus> OPEN = List.of(LeaveStatus.REQUEST, LeaveStatus.PENDING);

    private static User user(long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setRoles(Set.of(role));
        return u;
    }

    @Test
    void hrCountsOpenRequestsOfOthersWithACountQuery() {
        when(userService.getLoggedInUser()).thenReturn(user(7L, Role.HR_ADMIN));
        when(currentCompany.id()).thenReturn("ORG");
        when(leaveRepository.countOpenForHr(A, B, "ORG", OPEN, 7L)).thenReturn(9L);

        assertThat(service.pendingApprovalCount(A, B)).isEqualTo(9L);
        verify(leaveRepository, never()).findAllLeaveInTimeframe(any(), any(), any(), any());
    }

    @Test
    void managerCountsOnlyRequestsWaitingForThem() {
        User me = user(3L, Role.MANAGER_ADMIN);
        when(userService.getLoggedInUser()).thenReturn(me);
        when(currentCompany.id()).thenReturn("ORG");
        Leave mine = new Leave(), notYet = new Leave();
        mine.setId(1L);
        notYet.setId(2L);
        when(leaveRepository.findOpenForApprover(3L, "ORG", OPEN, A, B)).thenReturn(List.of(mine, notYet));
        when(leaveRules.leaveVisibleToManager(mine, me)).thenReturn(true);
        when(leaveRules.leaveVisibleToManager(notYet, me)).thenReturn(false);

        assertThat(service.pendingApprovalCount(A, B)).isEqualTo(1L);
    }

    @Test
    void employeeGetsNull() {
        when(userService.getLoggedInUser()).thenReturn(user(1L, Role.USER));

        assertThat(service.pendingApprovalCount(A, B)).isNull();
        verifyNoInteractions(leaveRepository);
    }
}
