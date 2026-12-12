package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.entity.Admin;
import com.carwash.repository.AdminRepository;
import com.carwash.service.TotpCodeService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 後台 TOTP 的整合測試共用設定：啟動完整的 Spring 環境（需要資料庫與 Redis，和 contextLoads 一樣），
 * 並把真正的 Security filter chain 掛到 MockMvc 上，驗證 token 範圍、角色、強制策略都是實際生效的。
 * 每個測試自己建立帳號、結束後刪除，不依賴也不改動種子資料。
 */
abstract class AbstractAdminTotpIntegrationTest {

    static final String PASSWORD = "Passw0rd1";

    @Autowired
    WebApplicationContext context;
    @Autowired
    AdminRepository adminRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    TotpCodeService totpCodeService;
    @Autowired
    ObjectMapper objectMapper;

    MockMvc mvc;
    final List<Long> createdAdminIds = new ArrayList<>();
    private static final AtomicInteger IP_SEQ = new AtomicInteger(1);

    @BeforeEach
    void buildMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class))
                .build();
    }

    @AfterEach
    void deleteCreatedAdmins() {
        adminRepository.deleteAllById(createdAdminIds);
        createdAdminIds.clear();
    }

    Admin createAdmin(AdminRole role) {
        Admin admin = adminRepository.save(Admin.builder()
                .username("it_" + role.name().toLowerCase() + "_" + UUID.randomUUID().toString().substring(0, 8))
                .password(passwordEncoder.encode(PASSWORD))
                .role(role)
                .branchId(role == AdminRole.ADMIN ? null : 1L)
                .status(1)
                .build());
        createdAdminIds.add(admin.getId());
        return admin;
    }

    /** 每個請求用不同的來源 IP（最後一個 X-Forwarded-For），避免同一個 IP 的頻率限制互相影響 */
    private static String nextIp() {
        return "198.51.100." + (IP_SEQ.getAndIncrement() % 250 + 1);
    }

    MvcResult send(MockHttpServletRequestBuilder builder, String token, Object body) throws Exception {
        builder.header("X-Forwarded-For", nextIp());
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mvc.perform(builder).andReturn();
    }

    JsonNode json(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        return content.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(content);
    }

    JsonNode login(Admin admin) throws Exception {
        MvcResult res = send(post("/api/admin/login"), null,
                Map.of("username", admin.getUsername(), "password", PASSWORD));
        return json(res).path("data");
    }

    int statusOf(String path, String token) throws Exception {
        return send(get(path), token, null).getResponse().getStatus();
    }

    String fullToken(Admin admin) throws Exception {
        return login(admin).path("token").asText();
    }

    /** 走完 setup + enable，回傳明文密鑰（只在測試記憶體中）；備用碼放進 lastBackupCodes */
    String enableTotp(String token) throws Exception {
        JsonNode setup = json(send(post("/api/admin/totp/setup"), token, null)).path("data");
        String secret = setup.path("secret").asText();
        MvcResult enabled = send(post("/api/admin/totp/enable"), token, Map.of("code", codeAtOffset(secret, 0)));
        lastBackupCodes = new ArrayList<>();
        json(enabled).path("data").path("backupCodes").forEach(n -> lastBackupCodes.add(n.asText()));
        return secret;
    }

    List<String> lastBackupCodes = new ArrayList<>();

    String codeAtOffset(String secret, int stepOffset) {
        return String.format("%06d", totpCodeService.codeForStep(secret, totpCodeService.currentStep() + stepOffset));
    }
}
