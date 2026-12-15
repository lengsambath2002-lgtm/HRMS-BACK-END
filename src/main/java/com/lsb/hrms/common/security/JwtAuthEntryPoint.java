package com.lsb.hrms.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class JwtAuthEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) throws IOException{
        String auth = request.getHeader("Authorization");
        SecurityErrors.write(response, HttpServletResponse.SC_UNAUTHORIZED,
                auth != null && auth.startsWith("Bearer ") ? "Session expired. Please sign in again." : "Sign in first.");
    }
}
