package com.kosign.bizweb_lms.platform.service;

import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.KosignUserDTO;
import com.kosign.bizweb_lms.employee.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SignupApprovalServiceTest {

    @Mock UserService userService;
    @Mock AccountAdminService authService;
    @InjectMocks SignupApprovalService service;

    private static KosignUserDTO employee(String id) {
        KosignUserDTO d = new KosignUserDTO();
        d.setUserId(id);
        return d;
    }

    @Test
    void checksTheRequestThenCreatesTheEmployeeThenApproves() throws Exception {
        when(authService.approve("new.joiner")).thenReturn(Map.of("userId", "new.joiner", "emailSent", true));

        Map<String, Object> out = service.approve(employee("new.joiner"));

        InOrder order = inOrder(authService, userService);
        order.verify(authService).requirePendingRequest("new.joiner");
        order.verify(userService).insertUserApproved(any());
        order.verify(authService).approve("new.joiner");
        assertThat(out).containsEntry("emailSent", true);
    }

    @Test
    void createsNothingForAnUnknownRequest() throws Exception {
        doThrow(new AuthException(HttpStatus.NOT_FOUND, "Sign-up request not found."))
                .when(authService).requirePendingRequest("ghost");

        assertThatThrownBy(() -> service.approve(employee("ghost"))).isInstanceOf(AuthException.class);
        verify(userService, never()).insertUserApproved(any());
        verify(authService, never()).approve(any());
    }

    @Test
    void refusesAMissingLoginId() throws Exception {
        assertThatThrownBy(() -> service.approve(employee(" "))).isInstanceOf(AuthException.class);
        verifyNoInteractions(userService);
    }

    @Test
    void rollsBackOnCheckedExceptionsToo() throws Exception {
        // insertUserApproved declares "throws Exception"; Spring only rolls back on unchecked ones by default
        Transactional tx = SignupApprovalService.class.getMethod("approve", KosignUserDTO.class)
                .getAnnotation(Transactional.class);
        assertThat(tx).isNotNull();
        assertThat(tx.rollbackFor()).contains(Exception.class);
    }
}
