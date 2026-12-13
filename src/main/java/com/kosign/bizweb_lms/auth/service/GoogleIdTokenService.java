package com.kosign.bizweb_lms.auth.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.kosign.bizweb_lms.common.exception.AuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/**
 * Verifies Google ID tokens from "Sign in with Google" (Google Identity Services).
 * Checks the signature against Google's public keys (cached by the verifier), the issuer,
 * the expiry, and that the token was issued for our OAuth client ID.
 */
@Service
public class GoogleIdTokenService {

    private static final Logger log = LoggerFactory.getLogger(GoogleIdTokenService.class);

    /** A verified Google identity. */
    public record GoogleIdentity(String subject, String email, String name, String picture) {}

    private final String clientId;
    private final GoogleIdTokenVerifier verifier;

    public GoogleIdTokenService(@Value("${app.auth.google.client-id:}") String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.verifier = this.clientId.isEmpty() ? null
                : new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                        .setAudience(List.of(this.clientId))
                        .build();
    }

    public boolean isEnabled() {
        return verifier != null;
    }

    public GoogleIdentity verify(String idToken) {
        if (!isEnabled()) {
            throw new AuthException(HttpStatus.NOT_FOUND, "Sign in with Google is not enabled.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Google sign-in token is missing.");
        }

        GoogleIdToken token;
        try {
            token = verifier.verify(idToken.trim());
        } catch (Exception e) {
            // Malformed token, or Google's key endpoint could not be reached
            log.warn("Google ID token could not be verified: {}", e.getMessage());
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Google sign-in failed. Please try again.");
        }
        if (token == null) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Google sign-in failed. Please try again.");
        }

        GoogleIdToken.Payload payload = token.getPayload();
        String email = payload.getEmail();
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Your Google account's email address is not verified.");
        }
        email = email.trim().toLowerCase(Locale.ROOT);

        // Which domains a company accepts is a per-company setting, checked in LocalAuthService.
        return new GoogleIdentity(payload.getSubject(), email,
                (String) payload.get("name"), (String) payload.get("picture"));
    }
}
