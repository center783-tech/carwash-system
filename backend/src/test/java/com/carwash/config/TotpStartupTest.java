package com.carwash.config;

import com.carwash.service.TotpCrypto;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** TOTP_ENC_KEY 缺失或不合法時，應用程式（Spring 容器）必須啟動失敗，不可退回預設值 */
class TotpStartupTest {

    @Configuration
    @EnableConfigurationProperties(TotpProperties.class)
    static class Config {
        @Bean
        TotpCrypto totpCrypto(TotpProperties properties) {
            return new TotpCrypto(properties);
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void missingKeyFailsContextStartup() {
        runner.run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(rootMessage(ctx.getStartupFailure())).contains("TOTP_ENC_KEY");
        });
    }

    @Test
    void blankKeyFailsContextStartup() {
        runner.withPropertyValues("security.totp.enc-key=").run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void wrongLengthKeyFailsContextStartup() {
        runner.withPropertyValues("security.totp.enc-key=dG9vLXNob3J0").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(rootMessage(ctx.getStartupFailure())).contains("32 bytes");
        });
    }

    @Test
    void validKeyStartsFine() {
        // 32 bytes 的測試專用假金鑰
        runner.withPropertyValues("security.totp.enc-key=dGVzdC1vbmx5LWZha2Uta2V5LW5vdC1hLXNlY3JldCE=")
                .run(ctx -> assertThat(ctx).hasNotFailed().hasSingleBean(TotpCrypto.class));
    }

    private static String rootMessage(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage());
    }
}
