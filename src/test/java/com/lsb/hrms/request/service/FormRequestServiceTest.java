package com.lsb.hrms.request.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lsb.hrms.board.service.BoardNotifier;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.dto.ManagerDto;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.ApprovalWorkflow;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.service.FindLevelManager;
import com.lsb.hrms.request.model.FormRequest;
import com.lsb.hrms.request.model.RequestForm;
import com.lsb.hrms.request.repository.FormRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FormRequestServiceTest {

    @Mock FormRequestRepository requests;
    @Mock RequestFormService formService;
    @Mock CurrentCompany currentCompany;
    @Mock FindLevelManager approvers;
    @Mock UserRepository userRepository;
    @Mock AttendanceCorrector corrector;
    @Mock BoardNotifier notifier;
    @Spy ObjectMapper json = new ObjectMapper();
    @InjectMocks FormRequestService service;

    final Organization org = new Organization();
    final Organization other = new Organization();
    User employee, manager, director, hr, outsider;
    User signedIn;

    private User user(long id, Organization o, Role... roles) {
        User u = new User();
        u.setId(id);
        u.setLoginId("u" + id);
        u.setFullName("User " + id);
        u.setOrganization(o);
        u.setRoles(new HashSet<>(Set.of(roles)));
        return u;
    }

    @BeforeEach
    void setUp() {
        org.setId("ORG");
        other.setId("OTHER");
        employee = user(1, org, Role.USER);
        manager = user(2, org, Role.MANAGER_ADMIN);
        director = user(3, org, Role.MANAGER_ADMIN);
        hr = user(4, org, Role.HR_ADMIN);
        outsider = user(9, other, Role.MANAGER_ADMIN);
        when(currentCompany.id()).thenReturn("ORG");
        when(currentCompany.user()).thenAnswer(i -> signedIn);
        when(currentCompany.owns(any())).thenAnswer(i -> {
            User u = i.getArgument(0);
            return u != null && u.getOrganization() == org;
        });
        for (User u : List.of(employee, manager, director, hr, outsider))
            when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(formService.fields(anyString())).thenAnswer(i -> new ObjectMapper().readValue((String) i.getArgument(0), List.class));
    }

    private RequestForm form(String kind) throws Exception {
        RequestForm f = new RequestForm();
        f.setId(10L);
        f.setOrgId("ORG");
        f.setName(RequestForm.ATTENDANCE_CORRECTION.equals(kind) ? "Attendance correction" : "Allowance");
        f.setKind(kind);
        f.setFieldsJson(json.writeValueAsString(RequestForm.ATTENDANCE_CORRECTION.equals(kind)
                ? FormFields.cleanFields(List.of(), kind)
                : FormFields.cleanFields(List.of(Map.of("key", "amount", "label", "Amount", "type", "AMOUNT", "required", true)), kind)));
        when(formService.own(10L)).thenReturn(f);
        return f;
    }

    private FormRequest send(String kind, Map<String, Object> values) throws Exception {
        form(kind);
        when(approvers.getApprovers(eq(employee), any())).thenReturn(List.of(
                new ManagerDto(2L, "User 2", "u2", 1, "workflow-level-1"),
                new ManagerDto(9L, "User 9", "u9", 2, "workflow-level-2"), // another company: skipped
                new ManagerDto(3L, "User 3", "u3", 3, "workflow-level-3")));
        signedIn = employee;
        service.submit(Map.of("formId", 10, "values", values));
        ArgumentCaptor<FormRequest> saved = ArgumentCaptor.forClass(FormRequest.class);
        verify(requests, atLeastOnce()).save(saved.capture());
        FormRequest r = saved.getValue();
        r.setId(100L);
        when(requests.findByIdAndOrgId(100L, "ORG")).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void sendingMakesTheApprovalStepsFromTheWorkflowAndTellsTheFirstApprover() throws Exception {
        FormRequest r = send(RequestForm.CUSTOM, Map.of("amount", "25"));

        assertThat(r.getSteps()).extracting(s -> s.getApprover().getId()).containsExactly(2L, 3L);
        assertThat(r.getSteps()).extracting(s -> s.getLevel()).containsExactly(1, 2);
        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.PENDING);
        verify(approvers).getApprovers(employee, ApprovalWorkflow.RequestType.HR_REQUEST);
        verify(notifier).send(eq(FormRequestService.NOTIFY_NEW), any(), eq(employee), eq(List.of(manager)), anyString(), anyString());
    }

    @Test
    void approversDecideInOrder() throws Exception {
        FormRequest r = send(RequestForm.CUSTOM, Map.of("amount", "25"));

        signedIn = director; // level 2 cannot go first
        assertThatThrownBy(() -> service.decide(100L, "APPROVED", null))
                .isInstanceOf(AuthException.class).extracting("status").isEqualTo(HttpStatus.FORBIDDEN);

        signedIn = manager;
        service.decide(100L, "APPROVED", "ok");
        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.IN_APPROVAL);
        verify(notifier).send(eq(FormRequestService.NOTIFY_NEW), any(), eq(employee), eq(List.of(director)), anyString(), anyString());

        signedIn = director;
        service.decide(100L, "APPROVED", null);
        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.APPROVED);
        assertThat(r.getDecidedBy()).isSameAs(director);
        verify(notifier).send(eq(FormRequestService.NOTIFY_DECIDED), any(), eq(director), eq(List.of(employee)), anyString(), anyString());
        verifyNoInteractions(corrector);
    }

    @Test
    void aRejectionEndsTheRequest() throws Exception {
        FormRequest r = send(RequestForm.CUSTOM, Map.of("amount", "25"));
        signedIn = manager;
        service.decide(100L, "REJECTED", "No budget");
        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.REJECTED);
        assertThat(r.getDecisionNote()).isEqualTo("No budget");

        signedIn = director;
        assertThatThrownBy(() -> service.decide(100L, "APPROVED", null)).hasMessageContaining("already been decided");
    }

    @Test
    void hrApprovesForEveryoneAndTheCorrectionIsApplied() throws Exception {
        String day = LocalDate.now().minusDays(1).toString();
        FormRequest r = send(RequestForm.ATTENDANCE_CORRECTION, Map.of("date", day, "checkIn", "08:00", "checkOut", "17:30"));
        verify(approvers).getApprovers(employee, ApprovalWorkflow.RequestType.ATTENDANCE);
        when(corrector.apply(any(), any(), any(), any(), anyString())).thenReturn("fixed");

        signedIn = hr;
        service.decide(100L, "APPROVED", null);

        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.APPROVED);
        assertThat(r.getAppliedNote()).isEqualTo("fixed");
        verify(corrector).apply(employee, LocalDate.parse(day), LocalTime.of(8, 0), LocalTime.of(17, 30), "Request #100");
    }

    @Test
    void hrCannotDecideTheirOwnRequestAndOthersCannotCancelIt() throws Exception {
        form(RequestForm.CUSTOM);
        when(approvers.getApprovers(eq(hr), any())).thenReturn(List.of(new ManagerDto(2L, "User 2", "u2", 1, "x")));
        signedIn = hr;
        service.submit(Map.of("formId", 10, "values", Map.of("amount", "5")));
        ArgumentCaptor<FormRequest> saved = ArgumentCaptor.forClass(FormRequest.class);
        verify(requests).save(saved.capture());
        FormRequest r = saved.getValue();
        r.setId(101L);
        when(requests.findByIdAndOrgId(101L, "ORG")).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.decide(101L, "APPROVED", null)).hasMessageContaining("your own request");
        signedIn = manager;
        assertThatThrownBy(() -> service.cancel(101L)).hasMessageContaining("Only the person who sent it");
        signedIn = hr;
        service.cancel(101L);
        assertThat(r.getStatus()).isEqualTo(FormRequest.Status.CANCELLED);
    }

    @Test
    void anHrAdminIsNeverTheirOwnApprover() throws Exception {
        // HR has no manager: the fallback names HR, i.e. the sender. They must not approve it themselves.
        form(RequestForm.CUSTOM);
        when(approvers.getApprovers(eq(hr), any())).thenReturn(List.of(new ManagerDto(4L, "User 4", "u4", 1, "hr")));
        signedIn = hr;
        service.submit(Map.of("formId", 10, "values", Map.of("amount", "5")));
        ArgumentCaptor<FormRequest> saved = ArgumentCaptor.forClass(FormRequest.class);
        verify(requests).save(saved.capture());
        FormRequest r = saved.getValue();
        r.setId(102L);
        when(requests.findByIdAndOrgId(102L, "ORG")).thenReturn(Optional.of(r));

        assertThat(r.getSteps()).isEmpty();
        assertThatThrownBy(() -> service.decide(102L, "APPROVED", null)).hasMessageContaining("your own request");
        when(requests.findOpen("ORG")).thenReturn(List.of(r));
        assertThat(service.waitingForMe()).isZero();
    }

    @Test
    void anotherCompanysRequestIsNotFound() {
        when(requests.findByIdAndOrgId(500L, "ORG")).thenReturn(Optional.empty());
        signedIn = hr;
        assertThatThrownBy(() -> service.decide(500L, "APPROVED", null))
                .isInstanceOf(AuthException.class).extracting("status").isEqualTo(HttpStatus.NOT_FOUND);
    }
}
