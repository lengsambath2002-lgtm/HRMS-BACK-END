package com.lsb.hrms.common.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** 401 and 403 from the security layer use the app's {status, statusCode, message} shape. */
class SecurityErrorsTest {

    @Test
    void writesTheAppErrorShape() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();

        SecurityErrors.write(res, 403, "Only HR can do \"this\".\nSorry");

        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentType()).startsWith("application/json");
        JsonNode body = new ObjectMapper().readTree(res.getContentAsString());
        assertThat(body.get("status").asBoolean()).isFalse();
        assertThat(body.get("statusCode").asInt()).isEqualTo(403);
        assertThat(body.get("message").asText()).isEqualTo("Only HR can do \"this\".\nSorry");
        assertThat(body.hasNonNull("date")).isTrue();
    }

    @Test
    void entryPointSaysSignInFirstWithoutAToken() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();

        new JwtAuthEntryPoint().commence(new MockHttpServletRequest(), res, null);

        assertThat(res.getStatus()).isEqualTo(401);
        assertThat(res.getContentAsString()).contains("\"message\":\"Sign in first.\"");
    }

    @Test
    void entryPointSaysExpiredWithAToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer old");
        MockHttpServletResponse res = new MockHttpServletResponse();

        new JwtAuthEntryPoint().commence(req, res, null);

        assertThat(res.getContentAsString()).contains("Session expired");
    }
}
