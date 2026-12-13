package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.common.security.JwtTokenUtils;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.auth.model.AuthAccount;
import com.kosign.bizweb_lms.auth.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.auth.repository.OtpTokenRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.auth.service.EmailService;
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

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** "Sign in with Google": which HRMS account a verified Google email may sign in to. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GoogleSignInTest {

    private static final String EMAIL = "dara@example.com";
    private static final String TOKEN = "google-id-token";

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

    @InjectMocks LocalAuthService authService;

    @BeforeEach
    void setUp() {
        when(googleIdTokenService.verify(TOKEN))
                .thenReturn(new GoogleIdTokenService.GoogleIdentity("sub-1", EMAIL, "Dara", null));
        when(roleService.getObject()).thenReturn(roleServiceBean);
        when(organizationRepository.findById(anyString())).thenReturn(Optional.empty());
        when(jwtTokenUtils.generateToken(anyString(), anyString())).thenReturn("hrms-jwt");
    }

    private static AuthAccount account(String userId, String orgId) {
        return AuthAccount.builder()
                .userId(userId).orgId(orgId).email(EMAIL)
                .requestStatus(AuthAccount.STATUS_APPROVED).enabled(true)
                .failedCount(2)
                .build();
    }

    private void employeeExists(String userId, String orgId, String activeStatus) {
        User user = new User();
        user.setLoginId(userId);
        user.setFullName("Dara");
        user.setActiveStatus(activeStatus);
        when(userRepository.findByLoginIdAndOrganization_Id(userId, orgId)).thenReturn(Optional.of(user));
    }

    @Test
    void signsInTheAccountThatUsesTheGoogleEmail() {
        AuthAccount acc = account("dara", "ORG_A");
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(acc));
        employeeExists("dara", "ORG_A", "Y");

        Map<String, Object> session = authService.loginWithGoogle(TOKEN, null);

        assertThat(session).containsEntry("token", "hrms-jwt").containsEntry("userId", "dara")
                .containsEntry("use_intt_id", "ORG_A");
        assertThat(acc.getFailedCount()).isZero();
        assertThat(acc.getLastLoginAt()).isNotNull();
        verify(accountRepository).save(acc);
    }

    @Test
    void rejectsWhenNoAccountUsesTheEmail() {
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of());

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .isInstanceOf(AuthException.class)
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
    }

    @Test
    void ignoresRemovedAccounts() {
        AuthAccount removed = account("dara", "ORG_A");
        removed.setRequestStatus(AuthAccount.STATUS_REMOVED);
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(removed));

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void asksWhichCompanyWhenSeveralAccountsUseTheEmail() {
        when(accountRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(List.of(account("dara", "ORG_A"), account("dara2", "ORG_B")));

        // No guessing and no session: the person picks a company, then the client signs in again with it.
        Map<String, Object> result = authService.loginWithGoogle(TOKEN, null);
        assertThat(result.get("chooseCompany")).isEqualTo(true);
        assertThat((List<?>) result.get("companies")).hasSize(2);
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
    }

    @Test
    void pendingSignUpRequestCannotSignIn() {
        AuthAccount pending = account("dara", "ORG_A");
        pending.setRequestStatus(AuthAccount.STATUS_PENDING);
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(pending));

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void lockedAccountStaysLocked() {
        AuthAccount locked = account("dara", "ORG_A");
        locked.setLocked(true);
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(locked));

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.LOCKED));
    }

    @Test
    void inactiveEmployeeCannotSignIn() {
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(account("dara", "ORG_A")));
        employeeExists("dara", "ORG_A", "N");

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(accountRepository, never()).save(any());
    }

    private void companyAllowsGoogleDomains(String orgId, String domains) {
        com.kosign.bizweb_lms.org.model.Organization org = new com.kosign.bizweb_lms.org.model.Organization();
        org.setId(orgId);
        org.setGoogleDomains(domains);
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
    }

    @Test
    void companyCanLimitGoogleSignInToItsDomains() {
        AuthAccount acc = account("dara", "ORG_A");
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(acc));
        employeeExists("dara", "ORG_A", "Y");
        companyAllowsGoogleDomains("ORG_A", "other-company.com");

        assertThatThrownBy(() -> authService.loginWithGoogle(TOKEN, null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(jwtTokenUtils, never()).generateToken(anyString(), anyString());
    }

    @Test
    void googleSignInWorksWhenTheDomainIsAllowed() {
        AuthAccount acc = account("dara", "ORG_A");
        when(accountRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(List.of(acc));
        employeeExists("dara", "ORG_A", "Y");
        companyAllowsGoogleDomains("ORG_A", "other.com, " + EMAIL.substring(EMAIL.indexOf('@')));

        assertThat(authService.loginWithGoogle(TOKEN, null)).containsEntry("userId", "dara");
    }

    @Test
    void splitsDomainSettings() {
        assertThat(LocalAuthService.splitDomains(" Acme.com, @acme.kh  acme.com,")).containsExactly("acme.com", "acme.kh");
        assertThat(LocalAuthService.splitDomains(null)).isEmpty();
    }

    @Test
    void invalidGoogleTokenIsRejectedBeforeAnyLookup() {
        when(googleIdTokenService.verify("forged"))
                .thenThrow(new AuthException(HttpStatus.UNAUTHORIZED, "Google sign-in failed. Please try again."));

        assertThatThrownBy(() -> authService.loginWithGoogle("forged", null))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verify(accountRepository, never()).findByEmailIgnoreCase(anyString());
    }

    @Test
    void googleSignInIsOffWithoutAClientId() {
        GoogleIdTokenService disabled = new GoogleIdTokenService("");
        assertThat(disabled.isEnabled()).isFalse();
        assertThatThrownBy(() -> disabled.verify(TOKEN))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void malformedTokenIsRejected() {
        GoogleIdTokenService enabled = new GoogleIdTokenService("client-id.apps.googleusercontent.com");
        assertThatThrownBy(() -> enabled.verify(""))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> enabled.verify("not-a-jwt"))
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }
}
