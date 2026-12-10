package com.kosign.bizweb_lms.filter;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import com.kosign.bizweb_lms.model.status.DeviceStatus;
import com.kosign.bizweb_lms.repository.DeviceManagementRepository;
import com.kosign.bizweb_lms.service.user.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@AllArgsConstructor
@RequiredArgsConstructor
public class FirebaseAuthenticationFilter extends OncePerRequestFilter {

    @Autowired
    private UserService userService;
    
    @Autowired
    private DeviceManagementRepository deviceRepository;
    
    private static final Logger logger = LoggerFactory.getLogger(FirebaseAuthenticationFilter.class);


    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.replace("Bearer ", "");
        try {
            FirebaseToken decodedToken = FirebaseAuth.getInstance().verifyIdToken(token);
            String roles = (String) decodedToken.getClaims().getOrDefault("roles", "");
            String bizplayId = (String) decodedToken.getClaims().get("bizplay_id");

            // create user if not exist
            if (bizplayId != null) {
                if (!userService.isUserExist(bizplayId)) {
                    userService.createUser(bizplayId);
                    logger.info("Created new user with bizplayId: {}", bizplayId);
                } else {
                    logger.info("User already exists with bizplayId: {}", bizplayId);
                }
            }

            // Device validation - check if user has an active device
            if (bizplayId != null) {
                Long userId = userService.getUserIdByBizplayId(bizplayId);
                if (userId != null) {
                    boolean hasActiveDevice = deviceRepository.existsByUserIdAndStatus(userId, DeviceStatus.ACTIVE);
                    if (!hasActiveDevice) {
                        logger.warn("User {} attempted to access API without an active device", bizplayId);
                        SecurityContextHolder.clearContext();
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.getWriter().write("{\"error\":\"No active device found. Please register your device first.\"}");
                        response.setContentType("application/json");
                        return;
                    }
                }
            }

            List<SimpleGrantedAuthority> authorities = Arrays.stream(roles.split(","))
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .collect(Collectors.toList());

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(decodedToken, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
            logger.info("Authenticated user with roles: {}", roles);
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
            logger.error("Authentication failed: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }
}
