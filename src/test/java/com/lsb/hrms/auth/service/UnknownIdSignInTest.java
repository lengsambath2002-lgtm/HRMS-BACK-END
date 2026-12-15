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

/** A wrong ID gets the same replies as a wrong password, so the sign-in reply does not tell real IDs apart. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UnknownIdSignInTest {

    @Mock AuthAccountRepository accountRepository;
    @Mock OtpTokenRepository otpRepository;
    @Mock UserRepository userRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock ObjectProvider<RoleService> roleService;
    @Mock BCryptPasswordEncoder passwordEncoder;
    @Mock JwtTokenUtils jwtTokenUtils;
    @Mock EmailService emailService;
    @Mock GoogleIdTokenService googleIdTokenService;
    @Mock AuthCodes authCodes;
    @Mock AuthCurrentUser authCurrentUser;

    @InjectMocks LocalAuthService authService;

    private AuthAccount real;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "maxFailedAttempts", 5);
        real = AuthAccount.builder().userId("dara").orgId("ORG_A").email("dara@example.com")
                .passwordHash("hash").requestStatus(AuthAccount.STATUS_APPROVED).enabled(true).failedCount(0).build();
        when(accountRepository.findByUserIdIgnoreCase("dara")).thenReturn(List.of(real));
        when(accountRepository.findByUserIdIgnoreCase("nobody")).thenReturn(List.of());
        when(accountRepository.findByEmailIgnoreCase(anyString())).thenReturn(List.of());
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);
    }

    @Test
    void realAndUnknownIdsGetTheSameRepliesUpToTheLock() {
        for (int i = 0; i < 6; i++) {
            AuthException forReal = failure("dara");
            AuthException forUnknown = failure("nobody");
            assertThat(forUnknown.getStatus()).as("try %d", i + 1).isEqualTo(forReal.getStatus());
            assertThat(forUnknown.getMessage()).as("try %d", i + 1).isEqualTo(forReal.getMessage());
        }
        assertThat(failure("nobody").getStatus()).isEqualTo(HttpStatus.LOCKED);
    }

    @Test
    void unknownIdsAreCountedSeparately() {
        failure("nobody");
        failure("nobody");

        assertThat(failure("NOBODY").getMessage()).contains("2 attempts left");
        assertThat(failure("someone-else").getMessage()).contains("4 attempts left");
    }

    private AuthException failure(String id) {
        try {
            authService.loginWithPassword(id, "wrong", null);
        } catch (AuthException e) {
            return e;
        }
        throw new AssertionError("sign-in should have failed");
    }
}
