package com.kosign.bizweb_lms.configuration.jwt;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogRedactorTest {

    @Test
    void masksPasswordsOnSignIn() {
        String out = LogRedactor.redactJson(
                "{\"userId\":\"test.joiner\",\"password\":\"q4cE*#3UT*\"}", "/api/v1/auth/credentials");
        assertEquals("{\"userId\":\"test.joiner\",\"password\":\"***\"}", out);
    }

    @Test
    void masksTemporaryPasswordAndTokensInResponses() {
        String out = LogRedactor.redactJson(
                "{\"payload\":{\"userId\":\"a\",\"emailSent\":true,\"temporaryPassword\":\"Ab3$xyz\",\"token\":\"eyJ.x.y\"}}",
                "/api/v1/auth/approve/a");
        assertFalse(out.contains("Ab3$xyz"));
        assertFalse(out.contains("eyJ.x.y"));
        assertTrue(out.contains("\"emailSent\":true"));
        assertTrue(out.contains("\"userId\":\"a\""));
    }

    @Test
    void masksNewPasswordEmailTokenAndOtpWhateverTheCase() {
        String out = LogRedactor.redactJson(
                "{\"NewPassword\" : \"S3cret!\",\"emailToken\":\"58fabc\",\"otpCode\":\"123456\"}", "/api/v1/auth/reset-password");
        assertEquals("{\"NewPassword\" : \"***\",\"emailToken\":\"***\",\"otpCode\":\"***\"}", out);
    }

    @Test
    void codeIsSecretOnlyOnAuthPaths() {
        String body = "{\"companyCode\":\"KOSIGN-1001\",\"code\":\"123456\"}";
        assertEquals("{\"companyCode\":\"KOSIGN-1001\",\"code\":\"***\"}",
                LogRedactor.redactJson(body, "/api/v1/auth/register/verify-email"));
        // Department codes elsewhere stay readable
        assertEquals("{\"code\":\"KS-GM-HRGA\"}", LogRedactor.redactJson("{\"code\":\"KS-GM-HRGA\"}", "/api/admin/org/units"));
    }

    @Test
    void keepsBooleanFlagsAndEscapedQuotes() {
        assertEquals("{\"mustChangePassword\":true,\"hasPassword\":false}",
                LogRedactor.redactJson("{\"mustChangePassword\":true,\"hasPassword\":false}", "/api/v1/auth/credentials"));
        assertEquals("{\"password\":\"***\",\"flnm\":\"A \\\"B\\\"\"}",
                LogRedactor.redactJson("{\"password\":\"p\\\"q\",\"flnm\":\"A \\\"B\\\"\"}", "/api/v1/auth/credentials"));
    }

    @Test
    void masksSecretQueryParameters() {
        assertEquals("id=test.joiner&token=***", LogRedactor.redactQuery("id=test.joiner&token=abc", "/api/v1/x"));
        assertEquals("id=a&companyCode=KOSIGN-1001",
                LogRedactor.redactQuery("id=a&companyCode=KOSIGN-1001", "/api/v1/auth/register/check-id"));
    }

    @Test
    void leavesEmptyAndNonJsonAlone() {
        assertNull(LogRedactor.redactJson(null, "/api/v1/auth/credentials"));
        assertEquals("", LogRedactor.redactJson("", "/api/v1/auth/credentials"));
        assertEquals("plain text", LogRedactor.redactJson("plain text", "/api/v1/auth/credentials"));
    }

    @Test
    void handlesVeryLongValuesWithoutStackOverflow() {
        // A base64 company logo is about 16 KB; the old pattern overflowed the stack at about 10 KB
        String logo = "data:image/png;base64," + "iVBORw0K".repeat(250_000);
        String body = "{\"logo\":\"" + logo + "\",\"note\":\"say \\\"hi\\\"\",\"otpCode\":\"123456\"}";
        String out = LogRedactor.redactJson(body, "/api/attendance/check_in_scan_ip");
        assertTrue(out.contains(logo));
        assertTrue(out.contains("\"note\":\"say \\\"hi\\\"\""));
        assertTrue(out.endsWith("\"otpCode\":\"***\"}"));
    }
}
