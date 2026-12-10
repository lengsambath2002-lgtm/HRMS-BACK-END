package com.kosign.bizweb_lms.configuration;

import com.kosign.bizweb_lms.configuration.jwt.JwtAuthEntryPoint;
import com.kosign.bizweb_lms.configuration.jwt.JwtTokenFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.Arrays;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfiguration {

    private final JwtTokenFilter jwtTokenFilter;
    private final JwtAuthEntryPoint authEntryPoint;

    public SecurityConfiguration(JwtTokenFilter jwtTokenFilter, JwtAuthEntryPoint authEntryPoint) {
        this.jwtTokenFilter = jwtTokenFilter;
        this.authEntryPoint = authEntryPoint;
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())  // Disable CSRF protection
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/actuator/health",
                                "/actuator/threaddump",
                                "/auth/**",
                                "/test/token/generate",
                                "/v3/api-docs/**",
                                "/swagger-resources/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/webjars/**",
                                "/swagger.json",
                                "/error/**",
                                "/auth/login",
                                // HRMS auth: sign-in, OTP, password reset, sign-up
                                "/v1/auth/credentials",
                                "/v1/auth/send-otp",
                                "/v1/auth/verify",
                                "/v1/auth/google",
                                "/v1/auth/forgot-password",
                                "/v1/auth/otp-confirm",
                                "/v1/auth/reset-password",
                                "/v1/auth/register",
                                "/v1/auth/register/check-id",
                                "/v1/auth/register/send-code",
                                "/v1/auth/register/verify-email",
                                "/v1/auth/departments/**",
                                "/v1/auth/users/**",
                                "/v1/empl/account/**",
                                // Company sign-up and company-code lookup for employee sign-up
                                "/v1/company/send-code",
                                "/v1/company/register",
                                "/v1/company/code/**",
                                "/v1/setup/**",
                                // Scanning machines sign their punches with their own key (checked in CheckInService)
                                "/v1/checkin/machine/punch"
                        ).permitAll()  // Allow open access to specified endpoints
                        .requestMatchers(HttpMethod.GET, "/files/**").permitAll()
                        .anyRequest()
                        .authenticated()  // Protect all other endpoints
                )
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authEntryPoint))
                .addFilterBefore(jwtTokenFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Browser origins allowed to call the API (app.cors.allowed-origins, comma-separated;
     * patterns like https://*.example.com work). Set it to the web app's URL in production.
     */
    @Bean
    public CorsFilter corsFilter(@org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origins:*}") String allowedOrigins) {
        final UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        final CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        config.setAllowedOriginPatterns(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(o -> !o.isEmpty()).toList());
        config.setAllowedHeaders(
                Arrays.asList(
                        "X-Requested-With",
                        "Origin",
                        "Content-Type",
                        "Accept",
                        "Authorization",
                        "Access-Control-Allow-Credentials",
                        "Access-Control-Allow-Headers",
                        "Access-Control-Allow-Methods",
                        "Access-Control-Allow-Origin",
                        "Access-Control-Expose-Headers",
                        "Access-Control-Max-Age",
                        "Access-Control-Request-Headers",
                        "Access-Control-Request-Method",
                        "Age",
                        "Allow",
                        "Alternates",
                        "Content-Range",
                        "Content-Disposition",
                        "Content-Description"
                )
        );
        config.setAllowedMethods(
                Arrays.asList("GET", "POST", "PUT", "OPTIONS", "DELETE", "PATCH")
        );
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }


}
