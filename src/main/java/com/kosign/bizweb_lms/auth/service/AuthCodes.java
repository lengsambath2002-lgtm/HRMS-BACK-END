package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.common.security.JwtTokenUtils;
import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.auth.model.Auth;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.auth.model.AuthAccount;
import com.kosign.bizweb_lms.auth.model.OtpToken;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.auth.repository.AuthAccountRepository;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.auth.repository.OtpTokenRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.auth.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/** One-time codes sent by e-mail: issuing, checking and cleaning up expired codes. */
@Service
@RequiredArgsConstructor
public class AuthCodes {

    private static final Logger log = LoggerFactory.getLogger(AuthCodes.class);
    public static final String PURPOSE_RESET = "RESET_PASSWORD";
    private final OtpTokenRepository otpRepository;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();
    @Value("${app.auth.otp-ttl-minutes:5}")
    private int otpTtlMinutes;
    @Value("${app.auth.otp-max-attempts:5}")
    private int otpMaxAttempts;
    @Value("${app.auth.otp-resend-seconds:30}")
    private int otpResendSeconds;

    /**
     * Emails a fresh 6-digit code. {@code key}/{@code scope} identify who it is for: a login ID and
     * its company, or an email address and "COMPANY_SIGNUP" during company registration.
     */
    public void issueCode(String key, String scope, String purpose, String email, String displayName) {
        otpRepository.findTopByUserIdAndOrgIdOrderByCreatedAtDesc(key, scope)
                .ifPresent(last -> {
                    long waited = Duration.between(last.getCreatedAt(), LocalDateTime.now()).getSeconds();
                    if (waited < otpResendSeconds) {
                        throw new AuthException(HttpStatus.TOO_MANY_REQUESTS,
                                "Please wait " + (otpResendSeconds - waited) + " seconds before requesting another code.");
                    }
                });

        String code = String.format("%06d", random.nextInt(1_000_000));
        otpRepository.invalidateAll(key, scope);
        otpRepository.save(OtpToken.builder()
                .userId(key)
                .orgId(scope)
                .codeHash(AuthText.sha256(code))
                .purpose(purpose)
                .expiresAt(LocalDateTime.now().plusMinutes(otpTtlMinutes))
                .attempts(0)
                .used(false)
                .createdAt(LocalDateTime.now())
                .build());

        String subject = PURPOSE_RESET.equals(purpose) ? "CO-HR password reset code" : "CO-HR verification code";
        String body = "Hello " + displayName + ",\n\n"
                + "Your CO-HR verification code is: " + code + "\n\n"
                + "It expires in " + otpTtlMinutes + " minutes. If you did not request it, ignore this email.\n";
        try {
            emailService.sendEmail(email, subject, body);
        } catch (Exception e) {
            log.error("Failed to email a verification code ({}): {}", purpose, e.getMessage());
            throw new AuthException(HttpStatus.BAD_GATEWAY, "Could not send the verification email. Try again later or contact HR.");
        }
    }

    /** Checks the latest code for {@code key}/{@code scope}; throws with a user-facing message when it is wrong. */
    public void verifyCode(String key, String scope, String code) {
        if (AuthText.isBlank(code)) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The verification code is required.");
        }
        OtpToken otp = otpRepository
                .findTopByUserIdAndOrgIdAndUsedFalseOrderByCreatedAtDesc(key, scope)
                .orElseThrow(() -> new AuthException(HttpStatus.BAD_REQUEST, "No active code. Request a new one."));
        if (otp.getExpiresAt().isBefore(LocalDateTime.now())) {
            otp.setUsed(true);
            otpRepository.save(otp);
            throw new AuthException(HttpStatus.BAD_REQUEST, "This code has expired. Request a new one.");
        }
        otp.setAttempts(otp.getAttempts() + 1);
        boolean matches = MessageDigest.isEqual(
                otp.getCodeHash().getBytes(StandardCharsets.UTF_8),
                AuthText.sha256(code.trim()).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            if (otp.getAttempts() >= otpMaxAttempts) {
                otp.setUsed(true);
                otpRepository.save(otp);
                throw new AuthException(HttpStatus.BAD_REQUEST, "Too many incorrect codes. Request a new one.");
            }
            otpRepository.save(otp);
            throw new AuthException(HttpStatus.BAD_REQUEST, "The verification code is incorrect.");
        }
        otp.setUsed(true);
        otpRepository.save(otp);
    }

    /** Removes expired codes once a day. */
    @Scheduled(cron = "0 30 3 * * ?")
    @Transactional
    public void purgeExpiredOtps() {
        int removed = otpRepository.deleteExpiredBefore(LocalDateTime.now().minusDays(1));
        if (removed > 0) log.info("Purged {} expired OTP codes", removed);
    }
}
