package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.CompanyRole;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.CompanyRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** The resolver used by long lists gives the same role as roleOf, with one roles query for the whole list. */
@ExtendWith(MockitoExtension.class)
class RoleResolverTest {

    @Mock CompanyRoleRepository roleRepository;
    @InjectMocks RoleService service;

    private static CompanyRole role(long id, Role base, boolean system) {
        CompanyRole r = new CompanyRole();
        r.setId(id);
        r.setOrgId("ORG_A");
        r.setBaseRole(base);
        r.setSystem(system);
        r.setName("r" + id);
        return r;
    }

    private static User user(Long companyRoleId, Role... roles) {
        Organization o = new Organization();
        o.setId("ORG_A");
        User u = new User();
        u.setOrganization(o);
        u.setCompanyRoleId(companyRoleId);
        u.setRoles(Set.of(roles));
        return u;
    }

    @Test
    void assignedRoleFirstThenTheBuiltInRoleOfTheAccessLevel() {
        CompanyRole employee = role(1, Role.USER, true);
        CompanyRole hr = role(3, Role.HR_ADMIN, true);
        CompanyRole teamLead = role(7, Role.MANAGER_ADMIN, false);
        when(roleRepository.existsByOrgId("ORG_A")).thenReturn(true);
        when(roleRepository.findByOrgIdOrderBySystemDescIdAsc("ORG_A")).thenReturn(List.of(employee, hr, teamLead));

        Function<User, CompanyRole> roleOf = service.resolver("ORG_A");

        assertThat(roleOf.apply(user(7L, Role.USER))).isSameAs(teamLead);      // assigned company role
        assertThat(roleOf.apply(user(null, Role.HR_ADMIN))).isSameAs(hr);      // built-in role of the level
        assertThat(roleOf.apply(user(null, Role.USER))).isSameAs(employee);
        assertThat(roleOf.apply(user(null, Role.CEO))).isNull();               // company has no CEO role
        // however many users: one list query, no per-user lookups
        verify(roleRepository, times(1)).findByOrgIdOrderBySystemDescIdAsc("ORG_A");
        verify(roleRepository, never()).findFirstByOrgIdAndBaseRoleAndSystemTrue(any(), any());
        verify(roleRepository, never()).findById(any());
    }
}
