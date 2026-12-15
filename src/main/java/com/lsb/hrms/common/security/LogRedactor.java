package com.lsb.hrms.common.security;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hides secrets (passwords, one-time codes, tokens) in request and response bodies before they are logged.
 * Matched by JSON key, case ignored; only string values are replaced, so flags like
 * {@code "mustChangePassword": true} stay readable.
 */
public final class LogRedactor {

    static final String MASK = "***";

    /** Keys that are secret on every endpoint. */
    private static final Set<String> SECRET_KEYS = Set.of(
            "password", "newpassword", "oldpassword", "currentpassword", "confirmpassword", "temporarypassword",
            "token", "accesstoken", "refreshtoken", "idtoken", "emailtoken", "devicetoken", "credential",
            "otp", "otpcode", "optcode", "setupcode", "secret", "otpauthuri");

    /** On auth and setup endpoints "code" is a one-time code; elsewhere it is a department or company code. */
    private static final Set<String> SECRET_KEYS_ON_AUTH = Set.of("code");

    /*
     * The string value is matched as runs of plain characters separated by escapes, all possessive.
     * The simpler (?:\\.|[^"\\])* recurses once per character in java.util.regex and throws
     * StackOverflowError on values of about 10 KB, such as a base64 company logo.
     */
    private static final Pattern JSON_STRING_FIELD =
            Pattern.compile("\"([A-Za-z_]+)\"(\\s*:\\s*)\"([^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+)\"");

    private LogRedactor() {
    }

    /** True for paths where "code" means a one-time code. */
    static boolean isAuthPath(String uri) {
        return uri != null && (uri.contains("/auth/") || uri.contains("/setup"));
    }

    /** True when a field or parameter with this name must not be logged on this path. */
    public static boolean isSecretKey(String key, String uri) {
        if (key == null) return false;
        String k = key.toLowerCase(Locale.ROOT);
        return SECRET_KEYS.contains(k) || (isAuthPath(uri) && SECRET_KEYS_ON_AUTH.contains(k));
    }

    private static final Pattern QUERY_PARAM = Pattern.compile("(^|&)([^=&]+)=([^&]*)");

    /** Returns the query string with the values of secret parameters replaced by {@value #MASK}. */
    public static String redactQuery(String query, String uri) {
        if (query == null || query.isEmpty()) return query;
        Matcher m = QUERY_PARAM.matcher(query);
        StringBuilder out = new StringBuilder(query.length());
        while (m.find()) {
            String replacement = isSecretKey(m.group(2), uri) ? m.group(1) + m.group(2) + "=" + MASK : m.group();
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Returns the body with every secret string value replaced by {@value #MASK}. */
    public static String redactJson(String body, String uri) {
        if (body == null || body.isEmpty()) return body;
        Matcher m = JSON_STRING_FIELD.matcher(body);
        StringBuilder out = new StringBuilder(body.length());
        while (m.find()) {
            String replacement = isSecretKey(m.group(1), uri)
                    ? "\"" + m.group(1) + "\"" + m.group(2) + "\"" + MASK + "\""
                    : m.group();
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }
}
