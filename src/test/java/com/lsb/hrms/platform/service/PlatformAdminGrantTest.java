package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.service.AuthCurrentUser;
import com.lsb.hrms.common.exception.AuthException;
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

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** A platform admin must be one named person with their own email. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlatformAdminGrantTest {

    @Mock AuthCurrentUser authCurrentUser;
    @Mock AuthAccountRepository accountRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock PlatformActivityService activity;

    @InjectMocks PlatformAdminService service;

    private AuthAccount me;
    private AuthAccount person;

    @BeforeEach
    void setUp() {
        me = account("boss", "Boss", "boss@example.com");
        me.setPlatformAdmin(true);
        person = account("dara", "Dara Sok", "dara@example.com");
        when(authCurrentUser.currentAccount()).thenReturn(Optional.of(me));
        when(accountRepository.findByUserIdAndOrgId("dara", "ORG_P")).thenReturn(Optional.of(person));
        when(accountRepository.findByPlatformAdminTrue()).thenReturn(List.of(me));
        Organization company = mock(Organization.class);
        when(company.isActive()).thenReturn(true);
        when(organizationRepository.findById("ORG_P")).thenReturn(Optional.of(company));
    }

    @Test
    void aNamedPersonWithTheirOwnEmailIsAdded() {
        service.grant("ORG_P", "dara");

        assertThat(person.isPlatformAdmin()).isTrue();
        verify(accountRepository).save(person);
    }

    @Test
    void anAccountWithoutEmailIsRefused() {
        person.setEmail(null);

        assertRefused();
    }

    @Test
    void anAccountWithoutNameIsRefused() {
        person.setFullName(" ");

        assertRefused();
    }

    @Test
    void anEmailAnotherPlatformAdminUsesIsRefused() {
        person.setEmail(" BOSS@example.com ");

        assertRefused();
    }

    private void assertRefused() {
        assertThatThrownBy(() -> service.grant("ORG_P", "dara")).isInstanceOf(AuthException.class);
        assertThat(person.isPlatformAdmin()).isFalse();
        verify(accountRepository, never()).save(any());
    }

    private static AuthAccount account(String id, String name, String email) {
        return AuthAccount.builder().userId(id).orgId("ORG_P").fullName(name).email(email)
                .requestStatus(AuthAccount.STATUS_APPROVED).enabled(true).platformAdmin(false).build();
    }
}
