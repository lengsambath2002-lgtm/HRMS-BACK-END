package com.lsb.hrms.auth.service;

import com.lsb.hrms.auth.model.AuthAccount;
import com.lsb.hrms.auth.repository.AuthAccountRepository;
import com.lsb.hrms.common.exception.AuthException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The signed-in platform admin's authenticator app (two-factor sign-in): set up with a QR code, confirm
 * with a first code, turn off with a current code. Setting up again replaces the old phone.
 */
@Service
@RequiredArgsConstructor
public class AuthenticatorService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticatorService.class);
    static final String ISSUER = "E-HRMS";

    private final AuthCurrentUser authCurrentUser;
    private final AuthAccountRepository accountRepository;
    private final TotpService totpService;

    @Transactional(readOnly = true)
    public Map<String, Object> status() {
        AuthAccount me = requirePlatformAdmin();
        return Map.of("enabled", me.hasAuthenticator());
    }

    /** A new secret to scan. Nothing changes for sign-in until {@link #enable} confirms a code from it. */
    @Transactional
    public Map<String, Object> setup() {
        AuthAccount me = requirePlatformAdmin();
        String secret = totpService.newSecret();
        me.setTotpPendingSecret(totpService.encrypt(secret));
        accountRepository.save(me);
        String label = AuthText.isBlank(me.getEmail()) ? me.getUserId() : me.getEmail();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("secret", secret);
        m.put("otpauthUri", totpService.otpauthUri(ISSUER, label, secret));
        return m;
    }

    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> enable(String code) {
        AuthAccount me = requirePlatformAdmin();
        String pending = totpService.decrypt(me.getTotpPendingSecret());
        if (pending == null) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Start the set-up again and scan the new QR code.");
        }
        long step = totpService.verify(pending, code, -1);
        if (step < 0) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The code is not correct. Check the time on your phone and try the newest code.");
        }
        me.setTotpSecret(me.getTotpPendingSecret());
        me.setTotpPendingSecret(null);
        me.setTotpLastStep(step);
        accountRepository.save(me);
        log.info("Authenticator app turned on for {} ({})", me.getUserId(), me.getOrgId());
        return Map.of("enabled", true);
    }

    @Transactional(noRollbackFor = AuthException.class)
    public Map<String, Object> disable(String code) {
        AuthAccount me = requirePlatformAdmin();
        if (!me.hasAuthenticator()) return Map.of("enabled", false);
        String secret = totpService.decrypt(me.getTotpSecret());
        long step = totpService.verify(secret, code, me.getTotpLastStep() == null ? -1 : me.getTotpLastStep());
        if (step < 0) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "The code is not correct. Check the time on your phone and try the newest code.");
        }
        me.setTotpSecret(null);
        me.setTotpPendingSecret(null);
        me.setTotpLastStep(null);
        accountRepository.save(me);
        log.info("Authenticator app turned off for {} ({})", me.getUserId(), me.getOrgId());
        return Map.of("enabled", false);
    }

    private AuthAccount requirePlatformAdmin() {
        AuthAccount me = authCurrentUser.currentAccount()
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        if (!me.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "The authenticator app is for platform admins.");
        }
        return me;
    }
}
