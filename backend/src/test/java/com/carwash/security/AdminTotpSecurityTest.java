package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.constant.SecurityConstants;
import com.carwash.entity.Admin;
import com.carwash.repository.AdminRepository;
import com.carwash.service.TotpCrypto;
import com.fasterxml.jackson.databind.JsonNode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 真正的 Security filter chain + 資料庫 + Redis：未啟用 2FA 的回歸、challengeToken 的限制、角色限制 */
@SpringBootTest
class AdminTotpSecurityTest extends AbstractAdminTotpIntegrationTest {

    @Autowired
    TotpCrypto totpCrypto;
    @Autowired
    AdminRepository repository;
    @Value("${jwt.secret}")
    String jwtSecret;

    @Test
    void loginWithoutTotpBehavesAsBefore() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);

        JsonNode data = login(admin);

        assertThat(data.path("token").asText()).isNotBlank();
        assertThat(data.path("status").isMissingNode() || data.path("status").isNull()).isTrue();
        assertThat(data.path("challengeToken").isNull() || data.path("challengeToken").isMissingNode()).isTrue();
        assertThat(statusOf("/api/admin/accounts", data.path("token").asText())).isEqualTo(200);
    }

    @Test
    void wrongPasswordStillFailsTheSameWay() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);

        MvcResult res = send(post("/api/admin/login"), null, Map.of("username", admin.getUsername(), "password", "Wrong1234"));

        assertThat(res.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(res).path("message").asText()).isEqualTo("帳號或密碼錯誤");
    }

    @Test
    void enabledAccountGetsOnlyAChallengeTokenAndNoFullToken() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        enableTotp(fullToken(admin));

        JsonNode data = login(admin);

        assertThat(data.path("status").asText()).isEqualTo("TOTP_REQUIRED");
        assertThat(data.path("challengeToken").asText()).isNotBlank();
        assertThat(data.path("token").isNull() || data.path("token").isMissingNode()).isTrue();
    }

    @Test
    void challengeTokenCannotReachAnyOtherEndpoint() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        enableTotp(fullToken(admin));
        String challenge = login(admin).path("challengeToken").asText();

        for (String path : new String[]{"/api/admin/accounts", "/api/admin/totp/status", "/api/employees",
                "/api/reservations/by-date-range?startDate=2026-01-01&endDate=2026-01-02", "/api/staff/orders"}) {
            assertThat(statusOf(path, challenge)).as(path).isEqualTo(401);
        }
        assertThat(send(post("/api/admin/totp/setup"), challenge, null).getResponse().getStatus()).isEqualTo(401);
        assertThat(send(post("/api/admin/totp/disable"), challenge,
                Map.of("password", PASSWORD, "code", "000000")).getResponse().getStatus()).isEqualTo(401);
        assertThat(send(post("/api/admin/password"), challenge,
                Map.of("currentPassword", PASSWORD, "newPassword", "Another1Pass")).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void verifyExchangesChallengeForAWorkingFullToken() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String secret = enableTotp(fullToken(admin));
        String challenge = login(admin).path("challengeToken").asText();

        // enable 已用掉目前這一步，下一步的驗證碼在允許的誤差內且比較新
        MvcResult res = send(post("/api/admin/totp/verify"), null,
                Map.of("challengeToken", challenge, "code", codeAtOffset(secret, 1)));

        assertThat(res.getResponse().getStatus()).isEqualTo(200);
        String full = json(res).path("data").path("token").asText();
        assertThat(full).isNotBlank();
        assertThat(statusOf("/api/admin/accounts", full)).isEqualTo(200);
    }

    @Test
    void aFullTokenIsNotAcceptedAsAChallengeToken() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String secret = enableTotp(fullToken(admin));
        String full = Jwts.builder().subject(admin.getUsername())
                .claim(SecurityConstants.CLAIM_USER_ID, admin.getId())
                .claim(SecurityConstants.CLAIM_ROLE, "ADMIN")
                .claim(SecurityConstants.CLAIM_SCOPE, SecurityConstants.SCOPE_FULL)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes())).compact();

        MvcResult res = send(post("/api/admin/totp/verify"), null,
                Map.of("challengeToken", full, "code", codeAtOffset(secret, 1)));

        assertThat(res.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(res).path("message").asText()).contains("逾時");
    }

    @Test
    void tokensIssuedBeforeScopeExistedKeepWorking() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        // 舊版 token 沒有 scope 欄位，上線後不能把已登入的人登出
        String legacy = Jwts.builder().subject(admin.getUsername())
                .claim(SecurityConstants.CLAIM_USER_ID, admin.getId())
                .claim(SecurityConstants.CLAIM_ROLE, "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes())).compact();

        assertThat(statusOf("/api/admin/totp/status", legacy)).isEqualTo(200);
    }

    @Test
    void secretIsStoredEncryptedInTheDatabase() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String token = fullToken(admin);
        String secret = json(send(post("/api/admin/totp/setup"), token, null)).path("data").path("secret").asText();

        Admin stored = repository.findById(admin.getId()).orElseThrow();

        assertThat(stored.getTotpSecretEnc()).isNotBlank().doesNotContain(secret);
        assertThat(totpCrypto.decrypt(stored.getTotpSecretEnc())).isEqualTo(secret);
        assertThat(stored.getTotpEnabled()).isFalse();
    }

    @Test
    void backupCodesAreStoredOnlyAsHashes() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        enableTotp(fullToken(admin));

        assertThat(lastBackupCodes).hasSize(10);
        // 直接用 SQL 層級的資料查：雜湊欄位不含明文
        for (String code : lastBackupCodes) {
            assertThat(adminRepository.findById(admin.getId())).isPresent();
        }
        var stored = context.getBean(com.carwash.repository.AdminTotpBackupCodeRepository.class)
                .findByAdminIdAndUsedAtIsNull(admin.getId());
        assertThat(stored).hasSize(10);
        assertThat(stored).allSatisfy(c -> {
            assertThat(c.getCodeHash()).startsWith("$2");
            assertThat(lastBackupCodes).doesNotContain(c.getCodeHash());
        });
    }

    @Test
    void lockoutAppliesThroughTheApiEvenForTheCorrectCode() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String secret = enableTotp(fullToken(admin));
        String challenge = login(admin).path("challengeToken").asText();

        for (int i = 0; i < 5; i++) {
            MvcResult res = send(post("/api/admin/totp/verify"), null, Map.of("challengeToken", challenge, "code", "000000"));
            assertThat(json(res).path("message").asText()).isEqualTo("驗證碼錯誤或已過期");
        }
        MvcResult locked = send(post("/api/admin/totp/verify"), null,
                Map.of("challengeToken", challenge, "code", codeAtOffset(secret, 1)));

        assertThat(locked.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(locked).path("message").asText()).contains("分鐘後再試");
    }

    @Test
    void staffCannotResetAndAdminCannotResetSelf() throws Exception {
        Admin boss = createAdmin(AdminRole.ADMIN);
        Admin staff = createAdmin(AdminRole.STAFF);
        String bossToken = fullToken(boss);
        String staffToken = fullToken(staff);
        enableTotp(staffToken);

        // STAFF 不能呼叫重置（角色限制），MANAGER 也不行
        assertThat(send(post("/api/admin/accounts/" + boss.getId() + "/totp/reset"), staffToken, null)
                .getResponse().getStatus()).isEqualTo(403);
        Admin manager = createAdmin(AdminRole.MANAGER);
        assertThat(send(post("/api/admin/accounts/" + staff.getId() + "/totp/reset"), fullToken(manager), null)
                .getResponse().getStatus()).isEqualTo(403);
        assertThat(repository.findById(staff.getId()).orElseThrow().getTotpEnabled()).isTrue();

        // ADMIN 不能重置自己
        enableTotp(bossToken);
        MvcResult self = send(post("/api/admin/accounts/" + boss.getId() + "/totp/reset"), bossToken, null);
        assertThat(self.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(self).path("message").asText()).contains("不能重置自己");
        assertThat(repository.findById(boss.getId()).orElseThrow().getTotpEnabled()).isTrue();

        // ADMIN 可以重置別人
        MvcResult other = send(post("/api/admin/accounts/" + staff.getId() + "/totp/reset"), bossToken, null);
        assertThat(other.getResponse().getStatus()).isEqualTo(200);
        Admin reset = repository.findById(staff.getId()).orElseThrow();
        assertThat(reset.getTotpEnabled()).isFalse();
        assertThat(reset.getTotpSecretEnc()).isNull();
    }

    @Test
    void disableAndRegenerateNeedPasswordAndCodeThroughTheApi() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String token = fullToken(admin);
        String secret = enableTotp(token);

        assertThat(json(send(post("/api/admin/totp/disable"), token, Map.of("password", "Wrong1234", "code", codeAtOffset(secret, 1))))
                .path("message").asText()).isEqualTo("密碼錯誤");
        assertThat(json(send(post("/api/admin/totp/backup-codes/regenerate"), token, Map.of("password", PASSWORD, "code", "000000")))
                .path("message").asText()).isEqualTo("驗證碼錯誤或已過期");
        assertThat(repository.findById(admin.getId()).orElseThrow().getTotpEnabled()).isTrue();

        MvcResult ok = send(post("/api/admin/totp/disable"), token, Map.of("password", PASSWORD, "code", codeAtOffset(secret, 1)));
        assertThat(ok.getResponse().getStatus()).isEqualTo(200);
        assertThat(repository.findById(admin.getId()).orElseThrow().getTotpEnabled()).isFalse();
    }

    @Test
    void employeeAndMemberStyleAccountsCannotUseTotpEndpoints() throws Exception {
        Admin employee = createAdmin(AdminRole.EMPLOYEE);

        assertThat(statusOf("/api/admin/totp/status", fullToken(employee))).isEqualTo(403);
        assertThat(send(post("/api/admin/totp/setup"), fullToken(employee), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(statusOf("/api/admin/totp/status", null)).isIn(401, 403);
    }

    @Test
    void changePasswordIsAvailableToEveryBackofficeRoleIncludingEmployees() throws Exception {
        Admin employee = createAdmin(AdminRole.EMPLOYEE);
        String token = fullToken(employee);

        MvcResult res = send(post("/api/admin/password"), token, Map.of("currentPassword", PASSWORD, "newPassword", "Another1Pass"));

        assertThat(res.getResponse().getStatus()).isEqualTo(200);
        assertThat(passwordEncoder.matches("Another1Pass", repository.findById(employee.getId()).orElseThrow().getPassword())).isTrue();
    }
}
