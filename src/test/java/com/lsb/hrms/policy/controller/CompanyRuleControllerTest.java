package com.lsb.hrms.policy.controller;

import com.lsb.hrms.attendance.service.AttendanceReminderService;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.policy.service.CompanyRuleService;
import com.lsb.hrms.policy.service.PolicyContextService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompanyRuleControllerTest {

    @Mock CompanyRuleService service;
    @Mock AttendanceReminderService reminders;
    @Mock RoleService roles;
    @Mock PolicyContextService policyContext;
    @InjectMocks CompanyRuleController controller;

    @Test
    void withoutIncludeTheRulesAreUnchanged() {
        Map<String, Object> rules = Map.of("leave", Map.of());
        when(service.all()).thenReturn(rules);

        assertThat(controller.all(null).getBody().getPayload()).isSameAs(rules);
        verifyNoInteractions(policyContext);
    }

    @Test
    void includeContextAddsTheLookups() {
        when(service.all()).thenReturn(Map.of("leave", Map.of()));
        when(policyContext.context()).thenReturn(Map.of("jobTypes", "x"));

        Map<String, Object> payload = controller.all("context").getBody().getPayload();

        assertThat(payload).containsKey("leave").containsEntry("context", Map.of("jobTypes", "x"));
    }
}
