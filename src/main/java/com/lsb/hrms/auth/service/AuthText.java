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

/** Small text helpers shared by the sign-in code: blank checks, trimming, masking e-mails, hashing codes. */
public final class AuthText {

    private AuthText() {}

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return email;
        int at = email.indexOf('@');
        String local = email.substring(0, at);
        int keep = Math.min(2, local.length());
        return local.substring(0, keep) + "*".repeat(Math.max(local.length() - keep, 3)) + email.substring(at);
    }

    static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Trimmed company ID, or null when none was given (there is no default company). */
    static String org(String orgId) {
        return isBlank(orgId) ? null : orgId.trim();
    }

    public static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static String trim(String s) {
        return s == null ? null : s.trim();
    }

    public static String nvl(String a, String b) {
        return isBlank(a) ? b : a;
    }
}
