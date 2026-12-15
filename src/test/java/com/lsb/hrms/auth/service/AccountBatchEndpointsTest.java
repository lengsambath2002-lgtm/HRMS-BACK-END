package com.lsb.hrms.auth.service;

import com.lsb.hrms.auth.controller.LocalAuthController;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.auth.repository.OtpTokenRepository;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.ProfileService;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.service.SignupApprovalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /v1/auth/approve-requests and /v1/auth/reset-locks through the controller with the real
 * AccountAdminService and SignupApprovalService (repositories and the signed-in user mocked).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountBatchEndpointsTest {

    @Mock AuthAccountRepository accountRepository;
    @Mock OtpTokenRepository otpRepository;
    @Mock UserRepository userRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock BCryptPasswordEncoder passwordEncoder;
    @Mock EmailService emailService;
    @Mock AuthCurrentUser authCurrentUser;
    @Mock LocalAuthService localAuthService;
    @Mock SignupService signupService;
    @Mock UserService userService;
    @Mock ProfileService profileService;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        AccountAdminService accounts = new AccountAdminService(accountRepository, otpRepository, userRepository,
                organizationRepository, passwordEncoder, emailService, authCurrentUser, localAuthService,
                mock(com.lsb.hrms.platform.service.PlatformActivityService.class));
        SignupApprovalService approvals = new SignupApprovalService(userService, accounts);
        LocalAuthController controller = new LocalAuthController(localAuthService, signupService, accounts, approvals, profileService, null);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        when(authCurrentUser.hrOrgId()).thenReturn("ORG_A");
    }

    private static AuthAccount account(String userId, String org, String status) {
        AuthAccount a = new AuthAccount();
        a.setUserId(userId);
        a.setOrgId(org);
        a.setRequestStatus(status);
        a.setPasswordHash("hash"); // already has a password: approve just saves (no email)
        a.setMustChangePassword(false);
        return a;
    }

    @Test
    void nonHrCallerGets403OnApproveRequestsAndNothingIsCreated() throws Exception {
        doThrow(new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can do this.")).when(authCurrentUser).requireHrAdmin();

        mvc.perform(post("/v1/auth/approve-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"userId\":\"new.joiner\"}]"))
                .andExpect(status().isForbidden());

        verify(userService, never()).insertUserApproved(any());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void nonHrCallerGets403OnResetLocksAndNothingIsUnlocked() throws Exception {
        doThrow(new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can do this.")).when(authCurrentUser).requireHrAdmin();

        mvc.perform(post("/v1/auth/reset-locks").contentType(MediaType.APPLICATION_JSON).content("[\"a.user\"]"))
                .andExpect(status().isForbidden());

        verify(accountRepository, never()).save(any());
    }

    @Test
    void anItemOfAnotherCompanyIsNotOkInBothBatches() throws Exception {
        when(accountRepository.findByUserIdIgnoreCase("other.user"))
                .thenReturn(List.of(account("other.user", "ORG_B", AuthAccount.STATUS_PENDING)));

        mvc.perform(post("/v1/auth/approve-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"userId\":\"other.user\"}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload[0].ok").value(false))
                .andExpect(jsonPath("$.payload[0].error").value("Sign-up request not found."));

        mvc.perform(post("/v1/auth/reset-locks").contentType(MediaType.APPLICATION_JSON).content("[\"other.user\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload[0].ok").value(false))
                .andExpect(jsonPath("$.payload[0].error").value("Account not found."));

        verify(userService, never()).insertUserApproved(any());
        verify(accountRepository, never()).save(any());
    }

    @Test
    void aDuplicateIdIsApprovedOnceAndTheRepeatReported() throws Exception {
        AuthAccount pending = account("new.joiner", "ORG_A", AuthAccount.STATUS_PENDING);
        when(accountRepository.findByUserIdIgnoreCase(any())).thenReturn(List.of(pending));

        mvc.perform(post("/v1/auth/approve-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"userId\":\"new.joiner\"},{\"userId\":\" NEW.joiner\"}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload[0].ok").value(true))
                .andExpect(jsonPath("$.payload[1].ok").value(false))
                .andExpect(jsonPath("$.payload[1].error").value("Duplicate."));

        verify(userService, times(1)).insertUserApproved(any());
    }

    @Test
    void aRequestThatIsNoLongerPendingIsNotApprovedAgain() throws Exception {
        when(accountRepository.findByUserIdIgnoreCase("old.hand"))
                .thenReturn(List.of(account("old.hand", "ORG_A", AuthAccount.STATUS_APPROVED)));

        mvc.perform(post("/v1/auth/approve-request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"old.hand\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/v1/auth/approve-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"userId\":\"old.hand\"}]"))
                .andExpect(jsonPath("$.payload[0].ok").value(false))
                .andExpect(jsonPath("$.payload[0].error").value("This sign-up request is no longer pending."));

        verify(userService, never()).insertUserApproved(any());
    }
}
