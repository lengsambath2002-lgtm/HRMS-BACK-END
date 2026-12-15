package com.lsb.hrms.auth.service;

import com.lsb.hrms.auth.model.Auth;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.common.exception.AuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** GET /v1/empl/account/{id} answers only for yourself, or HR about their own company. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountCheckScopeTest {

    @Mock AuthCurrentUser authCurrentUser;
    @Mock LocalAuthService localAuthService;
    @InjectMocks AccountAdminService service;

    @BeforeEach
    void setUp() {
        Auth me = new Auth();
        me.setUserId("dara");
        me.setUSE_INTT_ID("ORG_A");
        when(authCurrentUser.currentPrincipal()).thenReturn(Optional.of(me));
        when(localAuthService.resolve("dara", "ORG_A")).thenReturn(Optional.of(account("dara", "ORG_A")));
        when(localAuthService.resolve("sok", "ORG_A")).thenReturn(Optional.of(account("sok", "ORG_A")));
        when(localAuthService.resolve("other", "ORG_A")).thenReturn(Optional.of(account("other", "ORG_B")));
    }

    @Test
    void yourOwnAccount() {
        assertThat(service.isActiveAccount("dara", null)).isTrue();
    }

    @Test
    void someoneElseOnlyForHrOfTheSameCompany() {
        assertThat(service.isActiveAccount("sok", null)).isFalse();
        when(authCurrentUser.isHrAdmin()).thenReturn(true);
        assertThat(service.isActiveAccount("sok", null)).isTrue();
        assertThat(service.isActiveAccount("other", "ORG_B")).isFalse();
    }

    @Test
    void signedOutIsRefused() {
        when(authCurrentUser.currentPrincipal()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.isActiveAccount("dara", null)).isInstanceOf(AuthException.class);
    }

    private static AuthAccount account(String id, String org) {
        return AuthAccount.builder().userId(id).orgId(org).requestStatus(AuthAccount.STATUS_APPROVED).enabled(true).build();
    }
}
