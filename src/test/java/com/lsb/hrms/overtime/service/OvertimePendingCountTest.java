package com.lsb.hrms.overtime.service;

import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.overtime.model.OverTimeStatus;
import com.lsb.hrms.overtime.model.Overtime;
import com.lsb.hrms.overtime.repository.OverTimeRequestRepository;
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

/** pendingApprovalCount must give what GET /team/overtime-requests puts in total_count. */
@ExtendWith(MockitoExtension.class)
class OvertimePendingCountTest {

    @Mock OverTimeRequestRepository repository;
    @Mock UserService userService;
    @Mock DepartmentRepository departmentRepository;
    @Mock CurrentCompany currentCompany;
    @Mock OvertimeRules overtimeRules;
    @InjectMocks OvertimeQueryService service;

    private static final LocalDate A = LocalDate.of(2026, 11, 13), B = LocalDate.of(2026, 12, 13);
    private static final List<OverTimeStatus> OPEN = List.of(OverTimeStatus.REQUEST, OverTimeStatus.PENDING);

    private static User user(long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setRoles(Set.of(role));
        return u;
    }

    @Test
    void hrUsesTheCountQuery() {
        when(userService.getLoggedInUser()).thenReturn(user(7L, Role.HR_ADMIN));
        when(currentCompany.id()).thenReturn("ORG");
        when(repository.countOpenForHr(A, B, "ORG", OPEN, 7L)).thenReturn(4L);

        assertThat(service.pendingApprovalCount(A, B)).isEqualTo(4L);
    }

    @Test
    void managerCountsOnlyRequestsWaitingForThem() {
        User me = user(3L, Role.MANAGER_ADMIN);
        when(userService.getLoggedInUser()).thenReturn(me);
        when(currentCompany.id()).thenReturn("ORG");
        Overtime a = new Overtime(), b = new Overtime();
        a.setId(1L);
        b.setId(2L);
        when(repository.findOpenForApprover(3L, "ORG", OPEN, A, B)).thenReturn(List.of(a, b));
        when(overtimeRules.overtimeVisibleToManager(a, me)).thenReturn(true);
        when(overtimeRules.overtimeVisibleToManager(b, me)).thenReturn(true);

        assertThat(service.pendingApprovalCount(A, B)).isEqualTo(2L);
    }

    @Test
    void employeeGetsNull() {
        when(userService.getLoggedInUser()).thenReturn(user(1L, Role.USER));
        assertThat(service.pendingApprovalCount(A, B)).isNull();
    }
}
