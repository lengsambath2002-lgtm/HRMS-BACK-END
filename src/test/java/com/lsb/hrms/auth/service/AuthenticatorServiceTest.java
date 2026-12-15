package com.lsb.hrms.auth.service;

import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.common.exception.AuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Setting up, confirming and turning off the authenticator app, with real codes. */
class AuthenticatorServiceTest {

    private final TotpService totp = new TotpService("test-key");
    private final AuthCurrentUser current = mock(AuthCurrentUser.class);
    private final AuthAccountRepository repo = mock(AuthAccountRepository.class);
    private final AuthenticatorService service = new AuthenticatorService(current, repo, totp);
    private AuthAccount me;

    @BeforeEach
    void setUp() {
        me = AuthAccount.builder().userId("boss").orgId("ORG_P").email("boss@example.com").platformAdmin(true).build();
        when(current.currentAccount()).thenReturn(Optional.of(me));
    }

    private static String codeNow(String secret) {
        return TotpService.code(TotpService.unbase32(secret), System.currentTimeMillis() / 1000 / 30);
    }

    @Test
    void scanConfirmAndTurnOff() {
        Map<String, Object> s = service.setup();
        String secret = (String) s.get("secret");
        assertThat((String) s.get("otpauthUri")).contains("secret=" + secret);
        assertThat(me.hasAuthenticator()).isFalse(); // not on until a code is confirmed

        assertThatThrownBy(() -> service.enable("000000")).isInstanceOf(AuthException.class);
        service.enable(codeNow(secret));
        assertThat(me.hasAuthenticator()).isTrue();
        assertThat(me.getTotpSecret()).doesNotContain(secret);
        assertThat(service.status()).containsEntry("enabled", true);

        // the code just used cannot be used again to turn it off
        assertThatThrownBy(() -> service.disable(codeNow(secret))).isInstanceOf(AuthException.class);
        me.setTotpLastStep(me.getTotpLastStep() - 1);
        service.disable(codeNow(secret));
        assertThat(me.hasAuthenticator()).isFalse();
    }

    @Test
    void onlyPlatformAdmins() {
        me.setPlatformAdmin(false);

        assertThatThrownBy(service::setup).isInstanceOf(AuthException.class);
        verify(repo, never()).save(any());
    }
}
