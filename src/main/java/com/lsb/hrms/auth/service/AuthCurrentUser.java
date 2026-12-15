package com.lsb.hrms.auth.service;

import com.lsb.hrms.common.security.JwtTokenUtils;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.auth.model.Auth;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.model.OtpToken;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.org.repository.DepartmentRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.auth.repository.OtpTokenRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.auth.service.EmailService;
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
import org.springframework.stereotype.Component;

/** Who is signed in for this request, and whether they are an HR or platform admin. */
@Component
@RequiredArgsConstructor
public class AuthCurrentUser {

    private final AuthAccountRepository accountRepository;
    private final UserRepository userRepository;

    /** The signed-in user's login account, if any. */
    public Optional<AuthAccount> currentAccount() {
        return currentPrincipal()
                .flatMap(p -> accountRepository.findByUserIdAndOrgId(p.getUserId(), AuthText.org(p.getUSE_INTT_ID())));
    }

    /** Company of the signed-in user (HR actions are always limited to it). */
    public String hrOrgId() {
        return currentPrincipal().map(Auth::getUSE_INTT_ID).map(AuthText::org)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
    }

    /** True when the signed-in user is a platform super-admin. */
    public boolean isPlatformAdmin() {
        return currentPrincipal()
                .flatMap(p -> accountRepository.findByUserIdAndOrgId(p.getUserId(), AuthText.org(p.getUSE_INTT_ID())))
                .map(AuthAccount::isPlatformAdmin)
                .orElse(false);
    }

    public Optional<Auth> currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Auth auth) {
            return Optional.of(auth);
        }
        return Optional.empty();
    }

    boolean isHrAdmin() {
        return currentPrincipal()
                .flatMap(p -> userRepository.findByLoginIdAndOrganization_Id(p.getUserId(), AuthText.org(p.getUSE_INTT_ID())))
                .map(u -> u.getRoles() != null && u.getRoles().contains(Role.HR_ADMIN))
                .orElse(false);
    }

    void requireHrAdmin() {
        if (currentPrincipal().isEmpty()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        }
        if (!isHrAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only HR admins can do this.");
        }
    }
}
