package com.carwash.service;

import com.carwash.config.TotpProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpCodeServiceTest {

    private MutableClock clock;
    private TotpCodeService service;
    private String secret;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-13T00:00:10Z"));
        service = new TotpCodeService(new TotpProperties(), clock);
        secret = service.generateSecret();
    }

    private String code(long step) {
        return String.format("%06d", service.codeForStep(secret, step));
    }

    @Test
    void currentCodeMatchesAndReturnsItsStep() {
        long step = service.currentStep();

        assertThat(service.matchStep(secret, code(step))).hasValue(step);
    }

    @Test
    void oneStepEitherSideIsAccepted() {
        long step = service.currentStep();

        assertThat(service.matchStep(secret, code(step - 1))).hasValue(step - 1);
        assertThat(service.matchStep(secret, code(step + 1))).hasValue(step + 1);
    }

    @Test
    void twoStepsAwayIsRejected() {
        long step = service.currentStep();

        assertThat(service.matchStep(secret, code(step - 2))).isEmpty();
        assertThat(service.matchStep(secret, code(step + 2))).isEmpty();
    }

    @Test
    void codeExpiresAsTimePasses() {
        String old = code(service.currentStep());
        clock.advance(Duration.ofSeconds(31 * 2));

        assertThat(service.matchStep(secret, old)).isEmpty();
    }

    @Test
    void malformedCodesAreRejected() {
        assertThat(service.matchStep(secret, null)).isEmpty();
        assertThat(service.matchStep(secret, "12345")).isEmpty();
        assertThat(service.matchStep(secret, "abcdef")).isEmpty();
        assertThat(service.matchStep(secret, "1234567")).isEmpty();
    }

    @Test
    void knownRfc6238VectorProducesExpectedCode() {
        // RFC 6238 附錄 B：SHA1、密鑰 "12345678901234567890"（Base32）在 T=59 秒的 8 位碼是 94287082，6 位碼取後 6 碼
        String rfcSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

        assertThat(service.codeForStep(rfcSecret, 59 / 30)).isEqualTo(287082);
    }

    @Test
    void otpAuthUriContainsIssuerAccountAndParameters() {
        String uri = service.otpAuthUri("admin one", "ABCDEFGH");

        assertThat(uri).startsWith("otpauth://totp/CarwashAdmin:admin%20one?secret=ABCDEFGH")
                .contains("issuer=CarwashAdmin", "algorithm=SHA1", "digits=6", "period=30");
    }

    @Test
    void qrCodeIsAPngImage() {
        byte[] png = java.util.Base64.getDecoder().decode(service.qrPngBase64(service.otpAuthUri("a", secret)));

        assertThat(png).startsWith(new byte[]{(byte) 0x89, 'P', 'N', 'G'});
    }
}
