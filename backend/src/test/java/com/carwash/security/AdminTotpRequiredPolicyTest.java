package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.entity.Admin;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** security.totp.required-for-admin=true：尚未啟用 2FA 的總部 ADMIN 只能做設定，其他角色不受影響 */
@SpringBootTest
@TestPropertySource(properties = "security.totp.required-for-admin=true")
class AdminTotpRequiredPolicyTest extends AbstractAdminTotpIntegrationTest {

    @Test
    void adminWithoutTotpCanOnlyUseSetupEndpoints() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);

        JsonNode login = login(admin);
        assertThat(login.path("totpSetupRequired").asBoolean()).isTrue();
        String token = login.path("token").asText();

        MvcResult blocked = send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/accounts"), token, null);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(403);
        assertThat(json(blocked).path("message").asText()).contains("兩步驟驗證設定");
        assertThat(statusOf("/api/employees", token)).isEqualTo(403);
        assertThat(statusOf("/api/staff/orders", token)).isEqualTo(403);
        assertThat(send(post("/api/admin/password"), token,
                Map.of("currentPassword", PASSWORD, "newPassword", "Another1Pass")).getResponse().getStatus()).isEqualTo(403);

        assertThat(statusOf("/api/admin/totp/status", token)).isEqualTo(200);
        assertThat(json(send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/totp/status"), token, null))
                .path("data").path("required").asBoolean()).isTrue();
        assertThat(send(post("/api/admin/totp/setup"), token, null).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void completingSetupUnlocksTheSameToken() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);
        String token = fullToken(admin);
        assertThat(statusOf("/api/admin/accounts", token)).isEqualTo(403);

        enableTotp(token);

        assertThat(statusOf("/api/admin/accounts", token)).isEqualTo(200);
    }

    @Test
    void managerAndStaffAreNotForced() throws Exception {
        Admin manager = createAdmin(AdminRole.MANAGER);
        Admin staff = createAdmin(AdminRole.STAFF);

        JsonNode managerLogin = login(manager);
        assertThat(managerLogin.path("totpSetupRequired").isMissingNode() || managerLogin.path("totpSetupRequired").isNull()).isTrue();
        assertThat(statusOf("/api/admin/accounts", managerLogin.path("token").asText())).isEqualTo(200);
        assertThat(statusOf("/api/employees", fullToken(staff))).isEqualTo(200);
    }
}
