package com.kosign.bizweb_lms.configuration.jwt;

import com.kosign.bizweb_lms.model.Auth;
import com.kosign.bizweb_lms.model.status.Role;
import com.kosign.bizweb_lms.model.UserRole;
import com.kosign.bizweb_lms.service.auth.LocalAuthService;
import com.kosign.bizweb_lms.service.user.UserService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class JwtTokenFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(JwtTokenFilter.class);
    private final JwtTokenUtils jwtTokenUtil;
    private final LocalAuthService localAuthService;
    private final UserService getUserRole;

    public JwtTokenFilter(JwtTokenUtils jwtTokenUtil, @Lazy LocalAuthService localAuthService, @Lazy UserService getUserRole) {
        this.jwtTokenUtil = jwtTokenUtil;
        this.localAuthService = localAuthService;
        this.getUserRole = getUserRole;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain chain)
            throws ServletException, IOException {

        // Wrap request and response to cache body for logging
        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        String uri = wrappedRequest.getRequestURI();
        String method = wrappedRequest.getMethod();
        String queryString = wrappedRequest.getQueryString();
        String remoteAddr = wrappedRequest.getRemoteAddr();
        // Secrets (passwords, one-time codes, tokens) are masked everywhere they are logged.
        String fullUri = queryString != null ? uri + "?" + LogRedactor.redactQuery(queryString, uri) : uri;

        // Collect request parameters (query params and form params)
        Map<String, String[]> parameterMap = wrappedRequest.getParameterMap();
        String parameters = parameterMap.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + (LogRedactor.isSecretKey(entry.getKey(), uri)
                        ? LogRedactor.MASK : Arrays.toString(entry.getValue())))
                .collect(Collectors.joining(", "));

        // Collect important headers
        Map<String, String> headers = new HashMap<>();
        Enumeration<String> headerNames = wrappedRequest.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement();
            // Skip sensitive headers or log only important ones
            if (!headerName.equalsIgnoreCase("authorization") &&
                    !headerName.equalsIgnoreCase("cookie")) {
                headers.put(headerName, wrappedRequest.getHeader(headerName));
            } else if (headerName.equalsIgnoreCase("authorization")) {
                // Log only that Authorization header exists, not the value
                headers.put(headerName, "***");
            }
        }

        // File endpoints now require authentication - removed the skip logic

        final String requestTokenHeader = wrappedRequest.getHeader("Authorization");
        String username = null;
        String useInttId = null;
        String jwtToken = null;

        if (requestTokenHeader != null && requestTokenHeader.startsWith("Bearer ")) {
            jwtToken = requestTokenHeader.substring(7);
            try {
                username = jwtTokenUtil.getUsernameFromToken(jwtToken);
                useInttId = jwtTokenUtil.getUseInttIdFromToken(jwtToken);

                UserRole userRole = getUserRole.getUserRole(username, useInttId);
                Set<Role> role = userRole != null && userRole.getRoles() != null ? userRole.getRoles() : Set.of();
                log.debug("User: {}, URI: {}, Roles: {}", username, uri, role);

                // The organization module checks each role's permissions and scope itself.
                boolean orgArea = uri.startsWith("/api/admin/org/");
                if (orgArea || (role.contains(Role.MANAGER_ADMIN) && role.contains(Role.HR_ADMIN))) {
                    // Allow access to both /api/manager and /api/admin if both roles are present
                } else if (role.contains(Role.MANAGER_ADMIN) && uri.startsWith("/api/admin")) {
                    wrappedResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied");
                    return;
                } else if (role.contains(Role.USER)
                        && (uri.startsWith("/api/admin") || uri.startsWith("/api/manager") || uri.startsWith("/api/new")
                                || uri.startsWith("/manager/admin") || uri.startsWith("/admin"))
                        && !("GET".equalsIgnoreCase(method) && uri.startsWith("/api/admin/announcements"))) {
                    wrappedResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied");
                    return;
                } else if (role.contains(Role.HR_ADMIN) && uri.startsWith("/api/manager") && !uri.startsWith("/api/manager/admin")) {
                    // HR_ADMIN can access /api/manager/admin endpoints but not other /api/manager endpoints
                    wrappedResponse.sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied");
                    return;
                }

                // Additional check for /manager/admin endpoints - require MANAGER_ADMIN or
                // HR_ADMIN role
                if (uri.startsWith("/manager/admin") && !role.contains(Role.MANAGER_ADMIN)
                        && !role.contains(Role.HR_ADMIN)) {
                    wrappedResponse.sendError(HttpServletResponse.SC_FORBIDDEN,
                            "Access Denied: MANAGER_ADMIN or HR_ADMIN role required");
                    return;
                }

            } catch (ExpiredJwtException e) {
                log.debug("JWT token has expired");
                username = null;
            } catch (JwtException | IllegalArgumentException e) {
                // Malformed token or one not signed by this server
                log.debug("Rejected JWT token: {}", e.getMessage());
                username = null;
            }
        } else {
            logger.warn("JWT Token does not begin with Bearer String");
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null
                && jwtTokenUtil.validateToken(jwtToken)) {
            // Local lookup: the account must exist, be approved and enabled.
            localAuthService.loadPrincipal(username, useInttId).ifPresent(userDetails -> {
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(wrappedRequest));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }

        // Process the request to cache the body
        chain.doFilter(wrappedRequest, wrappedResponse);

        // Read request body after processing (for POST/PUT/PATCH requests)
        String requestBody = "";
        if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) ||
                "PATCH".equalsIgnoreCase(method)) {
            byte[] contentAsByteArray = wrappedRequest.getContentAsByteArray();
            if (contentAsByteArray.length > 0) {
                // Redact before truncating, so a cut cannot leave part of a secret behind
                requestBody = LogRedactor.redactJson(new String(contentAsByteArray, StandardCharsets.UTF_8), uri);
                // Limit body length for logging (first 1000 chars)
                if (requestBody.length() > 1000) {
                    requestBody = requestBody.substring(0, 1000) + "... [truncated]";
                }
            }
        }

        // Read response for logging
        int responseStatus = wrappedResponse.getStatus();
        byte[] responseContent = wrappedResponse.getContentAsByteArray();
        String responseBody = "";
        if (responseContent.length > 0) {
            responseBody = LogRedactor.redactJson(new String(responseContent, StandardCharsets.UTF_8), uri);
            // Limit body length for logging (first 1000 chars)
            if (responseBody.length() > 1000) {
                responseBody = responseBody.substring(0, 1000) + "... [truncated]";
            }
        }
        wrappedResponse.copyBodyToResponse();

        // Log comprehensive request details
        log.info(
                "\n================= HTTP REQUEST =================\n" +
                        "Method        : {}\n" +
                        "URI           : {}\n" +
                        "username      : {}\n" +
                        "Remote Address: {}\n" +
                        "Parameters    : {}\n" +
                        "Headers       : {}\n" +
                        "Body          : {}\n" +
                        "================================================",
                method,
                fullUri,
                username,
                remoteAddr,
                parameters.isEmpty() ? "none" : parameters,
                headers.isEmpty() ? "none" : headers,
                requestBody.isEmpty() ? "none" : requestBody);

        // Log HTTP response details
        log.info(
                "\n================= HTTP RESPONSE =================\n" +
                        "Method        : {}\n" +
                        "URI           : {}\n" +
                        "username      : {}\n" +
                        "Status        : {}\n" +
                        "Body          : {}\n" +
                        "=================================================",
                method,
                fullUri,
                username,
                responseStatus,
                responseBody.isEmpty() ? "none" : responseBody);

    }
}
