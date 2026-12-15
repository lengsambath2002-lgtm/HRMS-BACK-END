package com.lsb.hrms.employee.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.model.CompanyRole;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.CompanyRoleRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Changing base roles: who may do it, and that only HR admins can give or take away the HR admin role. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoleChangeAccessTest {

    @Mock CompanyRoleRepository roleRepository;
    @Mock UserRepository userRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock UserService userService;
    @Mock com.lsb.hrms.auth.repository.AuthAccountRepository accountRepository;
    @InjectMocks RoleService roleService;

    private final Organization org = new Organization();

    @BeforeEach
    void company() {
        org.setId("ORG_TEST");
    }

    private User user(String loginId, Role base, Set<String> permissions) {
        User u = new User();
        u.setId((long) loginId.hashCode());
        u.setLoginId(loginId);
        u.setOrganization(org);
        u.setRoles(new java.util.HashSet<>(Set.of(base)));
        if (permissions != null) {
            CompanyRole r = new CompanyRole();
            r.setPermissions(new java.util.LinkedHashSet<>(permissions));
            u.setCompanyRoleId(7L);
            when(roleRepository.findById(7L)).thenReturn(Optional.of(r));
        }
        return u;
    }

    private void signedIn(User me) {
        when(userService.getLoggedInUser()).thenReturn(me);
    }

    private void targets(User... users) {
        when(userRepository.findAllByLoginIdInAndOrganization_Id(anyList(), eq("ORG_TEST"))).thenReturn(List.of(users));
    }

    @Test
    void aPlainEmployeeCannotChangeRoles() {
        signedIn(user("emp", Role.USER, Set.of()));
        assertThatThrownBy(() -> roleService.requireCanSetBaseRoles(List.of("emp"), Set.of(Role.MANAGER_ADMIN)))
                .isInstanceOf(AuthException.class)
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void aRoleManagerCannotGiveHrAdmin() {
        signedIn(user("rm", Role.USER, Set.of("roles.manage")));
        assertThatThrownBy(() -> roleService.requireCanSetBaseRoles(List.of("rm"), Set.of(Role.HR_ADMIN)))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("Only HR admins");
    }

    @Test
    void aRoleManagerCannotTakeHrAdminAway() {
        signedIn(user("rm", Role.USER, Set.of("roles.manage")));
        targets(user("boss", Role.HR_ADMIN, null));
        assertThatThrownBy(() -> roleService.requireCanSetBaseRoles(List.of("boss"), Set.of(Role.USER)))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("Only HR admins");
    }

    @Test
    void aRoleManagerCanChangeOtherRoles() {
        signedIn(user("rm", Role.USER, Set.of("roles.manage")));
        targets(user("emp", Role.USER, null));
        assertThatCode(() -> roleService.requireCanSetBaseRoles(List.of("emp"), Set.of(Role.MANAGER_ADMIN)))
                .doesNotThrowAnyException();
    }

    @Test
    void anHrAdminCanGiveHrAdmin() {
        signedIn(user("hr", Role.HR_ADMIN, null));
        when(roleRepository.findFirstByOrgIdAndBaseRoleAndSystemTrue(any(), any())).thenReturn(Optional.empty());
        assertThatCode(() -> roleService.requireCanSetBaseRoles(List.of("emp"), Set.of(Role.HR_ADMIN)))
                .doesNotThrowAnyException();
    }
}
