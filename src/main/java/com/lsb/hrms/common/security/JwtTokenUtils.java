package com.lsb.hrms.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Issues and reads the HRMS access token. Tokens are signed locally with {@code jwt.secret}
 * and carry the claims {@code username} (login ID) and {@code useInttId} (organization ID).
 */
@Component
public class JwtTokenUtils implements Serializable {

    @Serial
    private static final long serialVersionUID = -2550185165626007488L;

    public static final long JWT_TOKEN_VALIDITY = 7 * 24 * 60 * 60;

    @Value("${jwt.secret}")
    private String secret;

    public String generateToken(String userId, String useInttId) {
        return generateToken(userId, useInttId, JWT_TOKEN_VALIDITY);
    }

    /** Token that expires after {@code validitySeconds} (platform admins get a shorter one). */
    public String generateToken(String userId, String useInttId, long validitySeconds) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", userId);
        claims.put("useInttId", useInttId);
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(userId)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + validitySeconds * 1000))
                .signWith(SignatureAlgorithm.HS512, secret)
                .compact();
    }

    public String getUsernameFromToken(String token) {
        return getAllClaimsFromToken(token).get("username", String.class);
    }

    public String getUseInttIdFromToken(String token) {
        return getAllClaimsFromToken(token).get("useInttId", String.class);
    }

    public Date getIssuedAtDateFromToken(String token) {
        return getClaimFromToken(token, Claims::getIssuedAt);
    }

    public Date getExpirationDateFromToken(String token) {
        return getClaimFromToken(token, Claims::getExpiration);
    }

    public <T> T getClaimFromToken(String token, Function<Claims, T> claimsResolver) {
        return claimsResolver.apply(getAllClaimsFromToken(token));
    }

    /** Verifies the signature; throws if the token is malformed, tampered with or expired. */
    private Claims getAllClaimsFromToken(String token) {
        return Jwts.parser().setSigningKey(secret).parseClaimsJws(token).getBody();
    }

    /** True when the signature is valid and the token has not expired. */
    public Boolean validateToken(String token) {
        try {
            return getUsernameFromToken(token) != null
                    && getExpirationDateFromToken(token).after(new Date());
        } catch (Exception e) {
            return false;
        }
    }
}
