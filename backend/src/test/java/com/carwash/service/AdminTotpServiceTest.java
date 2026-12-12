package com.carwash.service;

import com.carwash.config.TotpProperties;
import com.carwash.constant.AdminRole;
import com.carwash.controller.dto.TotpDtos;
import com.carwash.entity.Admin;
import com.carwash.entity.AdminTotpBackupCode;
import com.carwash.exception.BusinessException;
import com.carwash.repository.AdminRepository;
import com.carwash.repository.AdminTotpBackupCodeRepository;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 用真的加密、TOTP、BCrypt、JWT，只把資料庫與 Redis 換成記憶體版本 */
class AdminTotpServiceTest {

    private static final String IP = "203.0.113.9";

    private MutableClock clock;
    private TotpProperties props;
    private TotpCrypto crypto;
    private TotpCodeService codes;
    private BCryptPasswordEncoder encoder;
    private JwtTokenProvider jwt;
    private AdminRepository adminRepository;
    private AdminTotpBackupCodeRepository backupRepository;
    private TotpRateLimiter rateLimiter;
    private LoginAttemptService loginAttempts;
    private AdminTotpService service;

    private Admin admin;
    private final List<AdminTotpBackupCode> backupStore = new ArrayList<>();

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-13T00:00:10Z"));
        props = new TotpProperties();
        props.setEncKey(TotpCryptoTest.FAKE_KEY);
        crypto = new TotpCrypto(props);
        codes = new TotpCodeService(props, clock);
        encoder = new BCryptPasswordEncoder(4);

        jwt = new JwtTokenProvider();
        ReflectionTestUtils.setField(jwt, "secret", "test-only-jwt-secret-0123456789-abcdef-xyz");
        ReflectionTestUtils.setField(jwt, "expirationMs", 86_400_000L);
        ReflectionTestUtils.setField(jwt, "adminExpirationMs", 28_800_000L);

        admin = Admin.builder().id(7L).username("boss").password(encoder.encode("Passw0rd!"))
                .role(AdminRole.ADMIN).status(1).build();

        adminRepository = mock(AdminRepository.class);
        when(adminRepository.findByIdForUpdate(7L)).thenAnswer(i -> Optional.of(admin));
        when(adminRepository.findById(7L)).thenAnswer(i -> Optional.of(admin));
        when(adminRepository.save(any(Admin.class))).thenAnswer(i -> i.getArgument(0));

        backupRepository = mock(AdminTotpBackupCodeRepository.class);
        when(backupRepository.save(any(AdminTotpBackupCode.class))).thenAnswer(i -> {
            AdminTotpBackupCode c = i.getArgument(0);
            if (!backupStore.contains(c)) {
                backupStore.add(c);
            }
            return c;
        });
        when(backupRepository.findByAdminIdAndUsedAtIsNull(anyLong())).thenAnswer(i ->
                backupStore.stream().filter(c -> c.getUsedAt() == null).toList());
        doAnswer(i -> {
            backupStore.clear();
            return null;
        }).when(backupRepository).deleteByAdminId(anyLong());

        rateLimiter = mock(TotpRateLimiter.class);
        loginAttempts = mock(LoginAttemptService.class);

        service = new AdminTotpService(adminRepository, backupRepository, codes, crypto, props,
                new TotpAuditLog(), rateLimiter, loginAttempts, jwt, encoder, clock);
    }

    // ---------------------------------------------------------------- 工具

    /** 走完 setup + enable，回傳明文密鑰；備用碼放在 lastBackupCodes */
    private String secret;
    private List<String> lastBackupCodes;

    private void enableTotp() {
        TotpDtos.SetupResponse setup = service.setup(7L, IP);
        secret = setup.getSecret();
        lastBackupCodes = service.enable(7L, codeAt(0), IP);
        // enable 會把該時間步記為已使用；推進兩個步長，讓之後的測試即使取前一步（-1）也是沒用過的新驗證碼
        clock.advance(Duration.ofSeconds(60));
    }

    private String codeAt(int stepOffset) {
        return String.format("%06d", codes.codeForStep(secret, codes.currentStep() + stepOffset));
    }

    private String challenge() {
        return jwt.generateChallengeToken(UserPrincipal.fromAdmin(admin), 300);
    }

    private void assertFails(Runnable r, String message) {
        assertThatThrownBy(r::run).isInstanceOf(BusinessException.class).hasMessageContaining(message);
    }

    // ---------------------------------------------------------------- 設定與啟用

    @Test
    void setupStoresEncryptedSecretAndDoesNotEnable() {
        TotpDtos.SetupResponse setup = service.setup(7L, IP);

        assertThat(admin.getTotpEnabled()).isFalse();
        assertThat(admin.getTotpSecretEnc()).isNotBlank().doesNotContain(setup.getSecret());
        assertThat(crypto.decrypt(admin.getTotpSecretEnc())).isEqualTo(setup.getSecret());
        assertThat(setup.getOtpauthUri()).contains("secret=" + setup.getSecret());
        assertThat(setup.getQrCodeBase64()).isNotBlank();
    }

    @Test
    void enableRequiresValidCodeAndReturnsTenBackupCodes() {
        service.setup(7L, IP);
        secret = crypto.decrypt(admin.getTotpSecretEnc());

        assertFails(() -> service.enable(7L, "000000", IP), "驗證碼錯誤或已過期");
        assertThat(admin.getTotpEnabled()).isFalse();

        List<String> backup = service.enable(7L, codeAt(0), IP);

        assertThat(admin.getTotpEnabled()).isTrue();
        assertThat(admin.getTotpConfirmedAt()).isNotNull();
        assertThat(backup).hasSize(10).doesNotHaveDuplicates();
        assertThat(backupStore).hasSize(10);
        // 資料庫只存雜湊
        assertThat(backupStore).allSatisfy(c -> assertThat(c.getCodeHash()).startsWith("$2"));
        assertThat(backupStore.stream().map(AdminTotpBackupCode::getCodeHash).toList())
                .doesNotContainAnyElementsOf(backup);
    }

    @Test
    void enableWithoutSetupIsRejected() {
        assertFails(() -> service.enable(7L, "123456", IP), "請先產生密鑰");
    }

    @Test
    void setupWhenAlreadyEnabledIsRejected() {
        enableTotp();

        assertFails(() -> service.setup(7L, IP), "已啟用");
    }

    // ---------------------------------------------------------------- 登入第二步

    @Test
    void correctCodeVerifiesAndReplayIsRejected() {
        enableTotp();
        String code = codeAt(0);

        assertThat(service.verifyLogin(challenge(), code, IP).getId()).isEqualTo(7L);
        // 同一個時間步的同一組驗證碼不能用第二次
        assertFails(() -> service.verifyLogin(challenge(), code, IP), "驗證碼錯誤或已過期");
    }

    @Test
    void driftOfOneStepPassesButTwoStepsFails() {
        enableTotp();
        assertThat(service.verifyLogin(challenge(), codeAt(-1), IP)).isNotNull();

        clock.advance(Duration.ofSeconds(60));
        assertFails(() -> service.verifyLogin(challenge(), codeAt(-2), IP), "驗證碼錯誤或已過期");
        assertFails(() -> service.verifyLogin(challenge(), codeAt(2), IP), "驗證碼錯誤或已過期");
    }

    @Test
    void wrongCodeIsGenericAndCounted() {
        enableTotp();

        assertFails(() -> service.verifyLogin(challenge(), "000000", IP), "驗證碼錯誤或已過期");
        assertThat(admin.getTotpFailedAttempts()).isEqualTo(1);
    }

    @Test
    void invalidOrExpiredChallengeTokenIsRejected() {
        enableTotp();

        assertFails(() -> service.verifyLogin("garbage", codeAt(0), IP), "登入已逾時");
        // 正式 token 不能當 challengeToken 用
        String full = jwt.generateToken(UserPrincipal.fromAdmin(admin));
        assertFails(() -> service.verifyLogin(full, codeAt(0), IP), "登入已逾時");
        // 過期的 challengeToken
        String expired = jwt.generateChallengeToken(UserPrincipal.fromAdmin(admin), -1);
        assertFails(() -> service.verifyLogin(expired, codeAt(0), IP), "登入已逾時");
    }

    @Test
    void disabledAccountCannotCompleteLogin() {
        enableTotp();
        String token = challenge();
        admin.setStatus(0);

        assertFails(() -> service.verifyLogin(token, codeAt(0), IP), "登入已逾時");
    }

    @Test
    void lockAfterFiveFailuresRejectsEvenCorrectCodeUntilExpiry() {
        enableTotp();
        for (int i = 0; i < 5; i++) {
            assertFails(() -> service.verifyLogin(challenge(), "000000", IP), "驗證碼錯誤或已過期");
        }
        assertThat(admin.getTotpLockedUntil()).isNotNull();

        // 鎖定期間正確碼也被拒絕，且訊息提示剩餘時間
        assertFails(() -> service.verifyLogin(challenge(), codeAt(0), IP), "請 15 分鐘後再試");
        clock.advance(Duration.ofMinutes(14));
        assertFails(() -> service.verifyLogin(challenge(), codeAt(0), IP), "分鐘後再試");

        // 期滿後恢復
        clock.advance(Duration.ofMinutes(2));
        assertThat(service.verifyLogin(challenge(), codeAt(0), IP)).isNotNull();
        assertThat(admin.getTotpFailedAttempts()).isZero();
        assertThat(admin.getTotpLockedUntil()).isNull();
    }

    @Test
    void successResetsFailureCount() {
        enableTotp();
        assertFails(() -> service.verifyLogin(challenge(), "000000", IP), "驗證碼錯誤");
        service.verifyLogin(challenge(), codeAt(0), IP);

        assertThat(admin.getTotpFailedAttempts()).isZero();
    }

    // ---------------------------------------------------------------- 備用碼

    @Test
    void backupCodeWorksOnceOnly() {
        enableTotp();
        String backup = lastBackupCodes.get(0);

        assertThat(service.verifyLogin(challenge(), backup, IP)).isNotNull();
        assertFails(() -> service.verifyLogin(challenge(), backup, IP), "驗證碼錯誤或已過期");
        assertThat(backupStore.stream().filter(c -> c.getUsedAt() != null)).hasSize(1);
    }

    @Test
    void backupCodeIsCaseAndDashInsensitive() {
        enableTotp();

        assertThat(service.verifyLogin(challenge(), lastBackupCodes.get(1).replace("-", "").toLowerCase(), IP)).isNotNull();
    }

    @Test
    void regenerateInvalidatesOldCodes() {
        enableTotp();
        String old = lastBackupCodes.get(0);

        List<String> fresh = service.regenerateBackupCodes(7L, "Passw0rd!", codeAt(0), IP);

        assertThat(fresh).hasSize(10).doesNotContainAnyElementsOf(lastBackupCodes);
        assertFails(() -> service.verifyLogin(challenge(), old, IP), "驗證碼錯誤或已過期");
        clock.advance(Duration.ofSeconds(30));
        assertThat(service.verifyLogin(challenge(), fresh.get(0), IP)).isNotNull();
    }

    // ---------------------------------------------------------------- 停用與重置

    @Test
    void disableNeedsPasswordAndCode() {
        enableTotp();

        assertFails(() -> service.disable(7L, "wrong", codeAt(0), IP), "密碼錯誤");
        assertFails(() -> service.disable(7L, "Passw0rd!", "000000", IP), "驗證碼錯誤或已過期");
        assertThat(admin.getTotpEnabled()).isTrue();

        service.disable(7L, "Passw0rd!", codeAt(0), IP);

        assertThat(admin.getTotpEnabled()).isFalse();
        assertThat(admin.getTotpSecretEnc()).isNull();
        assertThat(backupStore).isEmpty();
    }

    @Test
    void regenerateNeedsPasswordAndCode() {
        enableTotp();

        assertFails(() -> service.regenerateBackupCodes(7L, "wrong", codeAt(0), IP), "密碼錯誤");
        assertFails(() -> service.regenerateBackupCodes(7L, "Passw0rd!", "000000", IP), "驗證碼錯誤或已過期");
    }

    @Test
    void adminCannotResetOwnTotp() {
        enableTotp();

        assertFails(() -> service.reset(7L, 7L, "boss", IP), "不能重置自己");
        assertThat(admin.getTotpEnabled()).isTrue();
    }

    @Test
    void adminCanResetSomeoneElse() {
        enableTotp();

        service.reset(7L, 1L, "root", IP);

        assertThat(admin.getTotpEnabled()).isFalse();
        assertThat(admin.getTotpSecretEnc()).isNull();
        assertThat(admin.getTotpLastUsedStep()).isNull();
        assertThat(backupStore).isEmpty();
    }

    @Test
    void statusReportsRemainingBackupCodes() {
        enableTotp();
        service.verifyLogin(challenge(), lastBackupCodes.get(0), IP);

        TotpDtos.StatusResponse status = service.status(7L);

        assertThat(status.isEnabled()).isTrue();
        assertThat(status.getBackupCodesRemaining()).isEqualTo(9);
        assertThat(status.isRequired()).isFalse();
        props.setRequiredForAdmin(true);
        assertThat(service.status(7L).isRequired()).isTrue();
    }

    @Test
    void rateLimiterIsConsultedBeforeCodeIsChecked() {
        enableTotp();
        org.mockito.Mockito.doThrow(new BusinessException("嘗試次數過多，請稍後再試"))
                .when(rateLimiter).check(anyString(), anyLong());

        assertFails(() -> service.verifyLogin(challenge(), codeAt(0), IP), "嘗試次數過多");
        assertThat(admin.getTotpFailedAttempts()).isZero();
    }
}
