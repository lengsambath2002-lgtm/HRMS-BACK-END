package com.lsb.hrms.auth.service;

import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.repository.OtpTokenRepository;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.security.JwtTokenUtils;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Platform admins sign in with password AND an emailed code; neither alone gives a session. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlatformAdminSecondStepTest {

    @Mock AuthAccountRepository accountRepository;
    @Mock OtpTokenRepository otpRepository;
    @Mock UserRepository userRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock ObjectProvider<RoleService> roleService;
    @Mock RoleService roleServiceBean;
    @Mock BCryptPasswordEncoder passwordEncoder;
    @Mock JwtTokenUtils jwtTokenUtils;
    @Mock EmailService emailService;
    @Mock GoogleIdTokenService googleIdTokenService;
    @Mock AuthCodes authCodes;
    @Mock AuthCurrentUser authCurrentUser;
    @Mock TotpService totpService;

    @InjectMocks LocalAuthService authService;

    private AuthAccount admin;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "otpTtlMinutes", 5);
        ReflectionTestUtils.setField(authService, "maxFailedAttempts", 5);
        when(roleService.getObject()).thenReturn(roleServiceBean);
        when(organizationRepository.findById(anyString())).thenReturn(Optional.empty());
        when(jwtTokenUtils.generateToken(anyString(), anyString())).thenReturn("hrms-jwt");
        when(jwtTokenUtils.generateToken(anyString(), anyString(), anyLong())).thenReturn("hrms-jwt");
        when(authCurrentUser.currentPrincipal()).thenReturn(Optional.empty());
        when(passwordEncoder.matches("right", "hash")).thenReturn(true);

        admin = AuthAccount.builder().userId("boss").orgId("ORG_P").email("boss@example.com")
                .passwordHash("hash").requestStatus(AuthAccount.STATUS_APPROVED).enabled(true).failedCount(0)
                .platformAdmin(true).build();
        when(accountRepository.findByUserIdIgnoreCase("boss")).thenReturn(List.of(admin));
        when(accountRepository.findByEmailIgnoreCase("boss@example.com")).thenReturn(List.of(admin));
        User user = new User();
        user.setLoginId("boss");
        user.setFullName("Boss");
        user.setActiveStatus("Y");
        when(userRepository.findByLoginIdAndOrganization_Id("boss", "ORG_P")).thenReturn(Optional.of(user));
    }

    @Test
    void rightPasswordEmailsACodeButGivesNoSession() {
        Map<String, Object> r = authService.loginWithPassword("boss", "right", null);

        assertThat(r).containsEntry("secondStepRequired", true).doesNotContainKey("token");
        assertThat(admin.getSecondStepUntil()).isAfter(LocalDateTime.now());
        verify(authCodes).issueCode(eq("boss"), eq("ORG_P"), eq(LocalAuthService.PURPOSE_LOGIN), eq("boss@example.com"), anyString());
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString(), anyLong());
    }

    @Test
    void theCodeAfterThePasswordSignsIn() {
        authService.loginWithPassword("boss", "right", null);

        Map<String, Object> session = authService.loginWithOtp("boss", null, "123456");

        assertThat(session).containsEntry("token", "hrms-jwt");
        assertThat(admin.getSecondStepUntil()).isNull();
    }

    @Test
    void aCodeAloneDoesNotSignIn() {
        assertThatThrownBy(() -> authService.loginWithOtp("boss", null, "123456"))
                .isInstanceOf(AuthException.class)
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(authCodes, never()).verifyCode(anyString(), anyString(), any());
    }

    @Test
    void anExpiredPasswordStepDoesNotCount() {
        admin.setSecondStepUntil(LocalDateTime.now().minusSeconds(1));

        assertThatThrownBy(() -> authService.loginWithOtp("boss", null, "123456"))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void noSignInCodeIsSentBeforeThePassword() {
        authService.sendOtp("boss", null, LocalAuthService.PURPOSE_LOGIN);

        verify(authCodes, never()).issueCode(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void googleIsOnlyTheFirstStepForAPlatformAdmin() {
        when(googleIdTokenService.verify("tok"))
                .thenReturn(new GoogleIdTokenService.GoogleIdentity("sub", "boss@example.com", "Boss", null));

        Map<String, Object> r = authService.loginWithGoogle("tok", null);

        assertThat(r).containsEntry("secondStepRequired", true).doesNotContainKey("token");
        verify(authCodes).issueCode(eq("boss"), eq("ORG_P"), eq(LocalAuthService.PURPOSE_LOGIN), eq("boss@example.com"), anyString());
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString(), anyLong());

        // the emailed code then finishes the sign-in, with the short platform admin session
        assertThat(authService.loginWithOtp("boss", null, "123456")).containsEntry("token", "hrms-jwt");
        verify(jwtTokenUtils).generateToken("boss", "ORG_P", 8 * 3600L);
    }

    @Test
    void anOrdinaryUserStillSignsInWithThePassword() {
        admin.setPlatformAdmin(false);

        assertThat(authService.loginWithPassword("boss", "right", null)).containsEntry("token", "hrms-jwt");
        verify(authCodes, never()).issueCode(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    // ------------------------------------------------------- shorter session

    @Test
    void aPlatformAdminTokenLastsEightHours() {
        authService.loginWithPassword("boss", "right", null);

        authService.loginWithOtp("boss", null, "123456");

        verify(jwtTokenUtils).generateToken("boss", "ORG_P", 8 * 3600L);
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
    }

    @Test
    void aPlatformAdminTokenOlderThanEightHoursIsRefused() {
        when(accountRepository.findByUserIdAndOrgId("boss", "ORG_P")).thenReturn(Optional.of(admin));

        assertThat(authService.loadPrincipal("boss", "ORG_P", hoursAgo(1))).isPresent();
        assertThat(authService.loadPrincipal("boss", "ORG_P", hoursAgo(9))).isEmpty();
        assertThat(authService.loadPrincipal("boss", "ORG_P", null)).isEmpty();
    }

    @Test
    void anOrdinaryUserKeepsTheLongSession() {
        admin.setPlatformAdmin(false);
        when(accountRepository.findByUserIdAndOrgId("boss", "ORG_P")).thenReturn(Optional.of(admin));

        assertThat(authService.loadPrincipal("boss", "ORG_P", hoursAgo(72))).isPresent();
        authService.loginWithPassword("boss", "right", null);
        verify(jwtTokenUtils).generateToken("boss", "ORG_P");
    }

    private static java.util.Date hoursAgo(int h) {
        return java.util.Date.from(java.time.Instant.now().minus(java.time.Duration.ofHours(h)));
    }

    // ------------------------------------------------------- authenticator app

    private void withAuthenticator() {
        admin.setTotpSecret("enc");
        when(totpService.decrypt("enc")).thenReturn("SECRET");
    }

    @Test
    void withTheAppThePasswordAsksForTheAppCodeAndSendsNoEmail() {
        withAuthenticator();

        Map<String, Object> r = authService.loginWithPassword("boss", "right", null);

        assertThat(r).containsEntry("secondStepRequired", true).containsEntry("method", "APP")
                .containsEntry("methods", List.of("APP", "EMAIL")).doesNotContainKey("token");
        verify(authCodes, never()).issueCode(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theAppCodeAfterThePasswordSignsIn() {
        withAuthenticator();
        when(totpService.verify("SECRET", "123456", -1L)).thenReturn(42L);
        authService.loginWithPassword("boss", "right", null);

        assertThat(authService.loginWithTotp("boss", null, "123456")).containsEntry("token", "hrms-jwt");
        assertThat(admin.getTotpLastStep()).isEqualTo(42L);
        assertThat(admin.getSecondStepUntil()).isNull();
    }

    @Test
    void anAppCodeAloneDoesNotSignIn() {
        withAuthenticator();

        assertThatThrownBy(() -> authService.loginWithTotp("boss", null, "123456"))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(totpService, never()).verify(anyString(), anyString(), anyLong());
    }

    @Test
    void wrongAppCodesLockTheAccount() {
        withAuthenticator();
        when(totpService.verify(anyString(), anyString(), anyLong())).thenReturn(-1L);
        authService.loginWithPassword("boss", "right", null);

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> authService.loginWithTotp("boss", null, "000000"))
                    .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        }
        assertThatThrownBy(() -> authService.loginWithTotp("boss", null, "000000"))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.LOCKED));
        assertThat(admin.isLocked()).isTrue();
    }

    @Test
    void theEmailedCodeStillWorksWhenThePhoneIsLost() {
        withAuthenticator();
        authService.loginWithPassword("boss", "right", null);

        authService.sendOtp("boss", null, LocalAuthService.PURPOSE_LOGIN);
        verify(authCodes).issueCode(eq("boss"), eq("ORG_P"), eq(LocalAuthService.PURPOSE_LOGIN), eq("boss@example.com"), anyString());
        assertThat(authService.loginWithOtp("boss", null, "123456")).containsEntry("token", "hrms-jwt");
    }
}
