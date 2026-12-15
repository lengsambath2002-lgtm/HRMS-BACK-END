package com.lsb.hrms.common.security;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * Writes a refusal from the security layer (401, 403) in the same {status, statusCode, message, date} shape
 * as every other API error, instead of Spring's own error body.
 */
public final class SecurityErrors {

    private SecurityErrors() {}

    public static void write(HttpServletResponse response, int status, String message) throws IOException {
        response.resetBuffer();
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(json(status, message));
        response.flushBuffer();
    }

    static String json(int status, String message) {
        return "{\"status\":false,\"statusCode\":" + status
                + ",\"message\":\"" + escape(message) + "\""
                + ",\"date\":\"" + LocalDateTime.now() + "\"}";
    }

    private static String escape(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.toString();
    }
}
