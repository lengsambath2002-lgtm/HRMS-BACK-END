package com.lsb.hrms.auth.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Authenticator app codes, checked against the RFC 6238 test values (SHA-1, last 6 digits). */
class TotpServiceTest {

    private final TotpService totp = new TotpService("test-key");
    private static final byte[] RFC_KEY = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private final String rfcSecret = TotpService.base32(RFC_KEY);

    @Test
    void matchesTheRfcTestValues() {
        assertThat(TotpService.code(RFC_KEY, 59 / 30)).isEqualTo("287082");
        assertThat(TotpService.code(RFC_KEY, 1111111109L / 30)).isEqualTo("081804");
        assertThat(TotpService.code(RFC_KEY, 1234567890L / 30)).isEqualTo("005924");
        assertThat(TotpService.code(RFC_KEY, 2000000000L / 30)).isEqualTo("279037");
    }

    @Test
    void base32RoundTrips() {
        assertThat(rfcSecret).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(TotpService.unbase32(rfcSecret)).isEqualTo(RFC_KEY);
        assertThat(totp.newSecret()).hasSize(32).matches("[A-Z2-7]+");
    }

    @Test
    void acceptsOneStepEitherSideAndRefusesReuse() {
        long now = 1111111109L;
        assertThat(totp.verify(rfcSecret, "081804", -1, now)).isEqualTo(now / 30);
        assertThat(totp.verify(rfcSecret, "081 804", -1, now + 30)).isEqualTo(now / 30);
        assertThat(totp.verify(rfcSecret, "081804", now / 30, now)).isEqualTo(-1);
        assertThat(totp.verify(rfcSecret, "081804", -1, now + 90)).isEqualTo(-1);
        assertThat(totp.verify(rfcSecret, "12345", -1, now)).isEqualTo(-1);
        assertThat(totp.verify(null, "081804", -1, now)).isEqualTo(-1);
    }

    @Test
    void secretsAreStoredEncrypted() {
        String stored = totp.encrypt(rfcSecret);

        assertThat(stored).doesNotContain(rfcSecret);
        assertThat(totp.decrypt(stored)).isEqualTo(rfcSecret);
        assertThat(new TotpService("another-key").decrypt(stored)).isNull();
        assertThat(totp.decrypt("not base64!")).isNull();
    }

    @Test
    void theQrLinkNamesTheApp() {
        assertThat(totp.otpauthUri("E-HRMS", "boss@example.com", "ABC"))
                .startsWith("otpauth://totp/E-HRMS:boss%40example.com?secret=ABC&issuer=E-HRMS");
    }
}
