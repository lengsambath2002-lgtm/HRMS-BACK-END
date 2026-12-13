package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.auth.service.LocalAuthService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

/** Confirms the emailed code for attendance check-in/out. Codes are issued and checked locally. */
@Service
@RequiredArgsConstructor
public class OtpService {
    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    private final LocalAuthService localAuthService;

    public boolean verify(String userId, String useInttId, String otpCode) {
        try {
            localAuthService.confirmOtp(userId, useInttId, otpCode);
            return true;
        } catch (AuthException e) {
            log.info("OTP verification failed for user {}: {}", userId, e.getMessage());
            return false;
        }
    }

    /**
     * Returns 200 with body {@code true} when the code is correct; otherwise the error status with a
     * JSON body {@code {"message": "..."}} (callers read the "message" field).
     */
    public ResponseEntity<?> verifyWithDetails(String userId, String useInttId, String otpCode) {
        try {
            localAuthService.confirmOtp(userId, useInttId, otpCode);
            return ResponseEntity.ok("true");
        } catch (AuthException e) {
            log.info("OTP verification failed for user {}: {}", userId, e.getMessage());
            String message = e.getMessage() == null ? "Invalid OTP" : e.getMessage().replace("\\", "\\\\").replace("\"", "\\\"");
            return ResponseEntity.status(e.getStatus()).body("{\"message\":\"" + message + "\"}");
        }
    }
}
