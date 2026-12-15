package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.model.Auth;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.service.AuthCurrentUser;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Platform company management: detail with the org structure, search with paging, overview figures. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanyManagementTest {

    @Mock AuthCurrentUser authCurrentUser;
    @Mock OrganizationRepository organizationRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock AuthAccountRepository accountRepository;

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
        acme.setCode("ACME");
        acme.setCreatedAt(LocalDateTime.now());
        when(organizationRepository.findById("ORG_A")).thenReturn(Optional.of(acme));
        when(accountRepository.findByOrgId("ORG_A")).thenReturn(List.of());
    }

    @Test
    void detailShowsTheUnitsWithHeadAndHeadcount() {
        Department root = unit(1L, "Head office", null, 10L);
        Department sales = unit(2L, "Sales", root, 99L); // head belongs to another company
        when(departmentRepository.findByOrganization_IdOrderBySortOrderAscNameAsc("ORG_A")).thenReturn(List.of(root, sales));
        when(userRepository.countActiveByDepartment("ORG_A")).thenReturn(List.<Object[]>of(new Object[]{2L, 3L}));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(10L, "Dara Sok", acme), user(99L, "Outsider", other())));

        Map<String, Object> d = service.companyDetail("ORG_A");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> units = (List<Map<String, Object>>) d.get("units");
        assertThat(units).hasSize(2);
        assertThat(units.get(0)).containsEntry("name", "Head office").containsEntry("parentId", null)
                .containsEntry("headName", "Dara Sok").containsEntry("headcount", 0L);
        assertThat(units.get(1)).containsEntry("parentId", 1L).containsEntry("headName", null).containsEntry("headcount", 3L);
        assertThat(d).containsKeys("activeEmployeeCount", "activeUsers30d", "lastActivityAt");
    }

    @Test
    void anHrAdminCannotOpenACompany() {
        when(authCurrentUser.isPlatformAdmin()).thenReturn(false);

        assertThatThrownBy(() -> service.companyDetail("ORG_A")).isInstanceOf(AuthException.class);
        verify(departmentRepository, never()).findByOrganization_IdOrderBySortOrderAscNameAsc(anyString());
    }

    @Test
    void searchEscapesWildcardsAndCapsThePageSize() {
        when(organizationRepository.search(any(), any(), any())).thenReturn(new PageImpl<>(List.of(acme), PageRequest.of(0, 100), 1));

        var page = service.searchCompanies("active", " A_1% ", 0, 500);

        ArgumentCaptor<String> q = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(organizationRepository).search(eq("ACTIVE"), q.capture(), p.capture());
        assertThat(q.getValue()).isEqualTo("%a\\_1\\%%");
        assertThat(p.getValue().getPageSize()).isEqualTo(100);
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getPagination().getTotalElements()).isEqualTo(1L);
    }

    @Test
    void overviewCountsSignupsPerWeek() {
        Organization old = new Organization();
        old.setCreatedAt(LocalDateTime.now().minusWeeks(3));
        when(organizationRepository.findAll()).thenReturn(List.of(acme, old));
        when(organizationRepository.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(acme, old));
        when(accountRepository.countByLastLoginAtGreaterThanEqual(any())).thenReturn(7L);

        Map<String, Object> s = service.companyStats();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> weeks = (List<Map<String, Object>>) s.get("signupsByWeek");
        assertThat(weeks).hasSize(12);
        assertThat(weeks.get(11)).containsEntry("count", 1L);
        assertThat(weeks.get(8)).containsEntry("count", 1L);
        assertThat(s).containsEntry("activeUsers30d", 7L);
    }

    private static Department unit(Long id, String name, Department parent, Long headUserId) {
        Department d = new Department();
        d.setId(id);
        d.setName(name);
        d.setParent(parent);
        d.setHeadUserId(headUserId);
        return d;
    }

    private static User user(Long id, String name, Organization org) {
        User u = new User();
        u.setId(id);
        u.setFullName(name);
        u.setOrganization(org);
        return u;
    }

    private static Organization other() {
        Organization o = new Organization();
        o.setId("ORG_B");
        return o;
    }
}
