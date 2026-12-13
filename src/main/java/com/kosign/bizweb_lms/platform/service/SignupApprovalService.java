package com.kosign.bizweb_lms.platform.service;

import com.kosign.bizweb_lms.auth.service.AccountAdminService;

import com.kosign.bizweb_lms.auth.service.LocalAuthService;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.KosignUserDTO;
import com.kosign.bizweb_lms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * HR approves a sign-up request in one step: the employee record is created and the login account
 * approved in the same transaction, so a failure in either leaves neither half-done.
 */
@Service
@RequiredArgsConstructor
public class SignupApprovalService {

    private final UserService userService;
    private final AccountAdminService accountAdminService;

    /** Returns what {@link LocalAuthService#approve} returns: {userId, emailSent, temporaryPassword?}. */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> approve(KosignUserDTO employee) throws Exception {
        if (employee == null || employee.getUserId() == null || employee.getUserId().isBlank()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Choose the sign-up request to approve.");
        }
        // Check the request first, so no employee is created for a request that doesn't exist.
        accountAdminService.requirePendingRequest(employee.getUserId());
        userService.insertUserApproved(employee);
        return accountAdminService.approve(employee.getUserId());
    }
}
