package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.model.Auth;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.service.AuthCurrentUser;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.PlanLimits;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.model.PlatformActivity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Plans and employee limits, and closing / reopening a company. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanyPlanAndClosingTest {

    @Mock AuthCurrentUser authCurrentUser;
    @Mock OrganizationRepository organizationRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock AuthAccountRepository accountRepository;
    @Mock PlatformActivityService activity;

    @InjectMocks CompanyService service;

    private Organization acme;

    @BeforeEach
    void setUp() {
        when(authCurrentUser.currentPrincipal()).thenReturn(Optional.of(new Auth()));
        when(authCurrentUser.isPlatformAdmin()).thenReturn(true);
        when(authCurrentUser.hrOrgId()).thenReturn("ORG_P");
        acme = new Organization();
        acme.setId("ORG_A");
        acme.setName("Acme");
        acme.setStatus(Organization.STATUS_ACTIVE);
        acme.setCreatedAt(LocalDateTime.now());
        when(organizationRepository.findById("ORG_A")).thenReturn(Optional.of(acme));
        when(accountRepository.findByOrgId("ORG_A")).thenReturn(List.of());
        when(departmentRepository.findByOrganization_IdOrderBySortOrderAscNameAsc("ORG_A")).thenReturn(List.of());
    }

    @Test
    void limitBlocksOneMoreEmployeeOnlyWhenFull() {
        acme.setEmployeeLimit(5);
        when(userRepository.countActiveByOrganization("ORG_A")).thenReturn(4L);
        PlanLimits.assertRoomForOneMore(acme, userRepository); // 5th fits

        when(userRepository.countActiveByOrganization("ORG_A")).thenReturn(5L);
        assertThatThrownBy(() -> PlanLimits.assertRoomForOneMore(acme, userRepository))
                .isInstanceOf(AuthException.class).hasMessageContaining("up to 5 active employees");

        acme.setEmployeeLimit(null); // no limit
        PlanLimits.assertRoomForOneMore(acme, userRepository);
    }

    @Test
    void approvingStartsTheTrialOnce() {
        acme.setStatus(Organization.STATUS_PENDING);
        service.approveCompany("ORG_A");
        assertThat(acme.getPlan()).isEqualTo("TRIAL");
        assertThat(acme.getEmployeeLimit()).isEqualTo(50);
        assertThat(acme.getTrialEndsAt()).isEqualTo(LocalDate.now().plusDays(30));
    }

    @Test
    void planIsCheckedAndRecorded() {
        Map<String, Object> body = new HashMap<>(Map.of("plan", "gold"));
        assertThatThrownBy(() -> service.updatePlan("ORG_A", body)).hasMessageContaining("Choose a plan");

        Map<String, Object> trial = new HashMap<>(Map.of("plan", "TRIAL"));
        assertThatThrownBy(() -> service.updatePlan("ORG_A", trial)).hasMessageContaining("last day of the trial");

        Map<String, Object> bad = new HashMap<>(Map.of("plan", "STARTER", "employeeLimit", "0"));
        assertThatThrownBy(() -> service.updatePlan("ORG_A", bad)).hasMessageContaining("at least 1");

        service.updatePlan("ORG_A", new HashMap<>(Map.of("plan", "standard", "employeeLimit", "200",
                "trialEndsAt", "2027-01-31")));
        assertThat(acme.getPlan()).isEqualTo("STANDARD");
        assertThat(acme.getEmployeeLimit()).isEqualTo(200);
        assertThat(acme.getTrialEndsAt()).isNull(); // only a trial has an end date
        verify(activity).record(eq("ORG_A"), eq(PlatformActivity.PLAN), isNull(), isNull(),
                eq("plan: none, limit none -> STANDARD, limit 200"));
    }

    @Test
    void closeNeedsReasonAndKeepsDataUntilRetentionEnds() {
        assertThatThrownBy(() -> service.closeCompany("ORG_A", " ")).isInstanceOf(AuthException.class);

        service.closeCompany("ORG_A", "Contract ended");
        assertThat(acme.getStatus()).isEqualTo(Organization.STATUS_CLOSED);
        assertThat(acme.getClosedAt()).isNotNull();
        assertThat(service.deleteAfter(acme)).isEqualTo(LocalDate.now().plusDays(30));
        verify(activity).record(eq("ORG_A"), eq(PlatformActivity.CLOSE), isNull(), eq("Contract ended"), anyString());

        service.reopenCompany("ORG_A");
        assertThat(acme.isActive()).isTrue();
        assertThat(acme.getClosedAt()).isNull();
    }

    @Test
    void cannotCloseOwnCompanyOrReopenAfterDeletion() {
        when(authCurrentUser.hrOrgId()).thenReturn("ORG_A");
        assertThatThrownBy(() -> service.closeCompany("ORG_A", "x")).hasMessageContaining("your own company");

        acme.setStatus(Organization.STATUS_CLOSED);
        acme.setDataDeletedAt(LocalDateTime.now());
        assertThatThrownBy(() -> service.reopenCompany("ORG_A")).hasMessageContaining("already been deleted");
    }

    @Test
    void retentionIsDueOnlyAfterThePeriod() {
        LocalDateTime now = LocalDateTime.now();
        acme.setStatus(Organization.STATUS_CLOSED);
        acme.setClosedAt(now.minusDays(29));
        assertThat(CompanyDataRetention.isDue(acme, now, 30)).isFalse();
        acme.setClosedAt(now.minusDays(31));
        assertThat(CompanyDataRetention.isDue(acme, now, 30)).isTrue();
        acme.setDataDeletedAt(now);
        assertThat(CompanyDataRetention.isDue(acme, now, 30)).isFalse();
        acme.setDataDeletedAt(null);
        acme.setStatus(Organization.STATUS_ACTIVE); // reopened
        assertThat(CompanyDataRetention.isDue(acme, now, 30)).isFalse();
    }

    @Test
    void csvQuotesAndNeutralisesFormulas() {
        assertThat(CompanyExportService.row("a,b", "say \"hi\"", null, 5, "=SUM(A1)", "-12"))
                .isEqualTo("\"a,b\",\"say \"\"hi\"\"\",,5,'=SUM(A1),-12");
    }
}
