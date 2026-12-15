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

    @InjectMocks LocalAuthService authService;

    private AuthAccount admin;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "otpTtlMinutes", 5);
        ReflectionTestUtils.setField(authService, "maxFailedAttempts", 5);
        when(roleService.getObject()).thenReturn(roleServiceBean);
        when(organizationRepository.findById(anyString())).thenReturn(Optional.empty());
        when(jwtTokenUtils.generateToken(anyString(), anyString())).thenReturn("hrms-jwt");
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
    void googleCannotSignInAPlatformAdmin() {
        when(googleIdTokenService.verify("tok"))
                .thenReturn(new GoogleIdTokenService.GoogleIdentity("sub", "boss@example.com", "Boss", null));

        assertThatThrownBy(() -> authService.loginWithGoogle("tok", null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
    }

    @Test
    void anOrdinaryUserStillSignsInWithThePassword() {
        admin.setPlatformAdmin(false);

        assertThat(authService.loginWithPassword("boss", "right", null)).containsEntry("token", "hrms-jwt");
        verify(authCodes, never()).issueCode(anyString(), anyString(), anyString(), anyString(), anyString());
    }
}
