package com.lsb.hrms.policy.service;

import com.lsb.hrms.checkin.service.CheckInService;
import com.lsb.hrms.common.security.ApiAccess;
import com.lsb.hrms.common.tenant.CompanySettings;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.leave.service.LeaveOpsService;
import com.lsb.hrms.overtime.service.JobTypeService;
import com.lsb.hrms.schedule.service.WorkScheduleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PolicyContextServiceTest {

    @Mock RoleService roleService;
    @Mock CompanySettings companySettings;
    @Mock LeaveOpsService leaveOpsService;
    @Mock JobTypeService jobTypeService;
    @Mock WorkScheduleService workScheduleService;
    @Mock CheckInService checkInService;
    @Mock ApiAccess apiAccess;
    @InjectMocks PolicyContextService service;

    @Test
    void leaveTypesFollowTheRuleOfGetAdminLeaveTypes() {
        when(apiAccess.allows("/admin/leave-types", "GET")).thenReturn(false);

        Map<String, Object> m = service.context();

        assertThat(m).containsKey("leaveTypes");
        assertThat(m.get("leaveTypes")).isNull();
        verify(companySettings, never()).leaveSettings(anyString());
    }
}
