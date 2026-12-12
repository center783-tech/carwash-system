package com.carwash.config;

import com.carwash.entity.Admin;
import com.carwash.repository.AdminRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * 啟動時的安全檢查：
 * 1. JWT_SECRET 還是範例值：預設只記 ERROR；設 security.reject-placeholder-secrets=true（環境變數
 *    REJECT_PLACEHOLDER_SECRETS）就直接讓應用程式啟動失敗。預設不擋，避免現有部署因為舊設定突然起不來。
 * 2. 後台帳號仍在用預設密碼（V016 種子帳號 admin／admin，或密碼和帳號相同）：只記 ERROR，不擋啟動。
 * 只記帳號名稱，不記任何密碼內容。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityStartupCheck {

    private static final String DEFAULT_ADMIN_PASSWORD = "admin";

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Value("${security.reject-placeholder-secrets:false}")
    private boolean rejectPlaceholderSecrets;

    @PostConstruct
    void checkJwtSecret() {
        if (!isPlaceholderSecret(jwtSecret)) {
            return;
        }
        String message = "JWT_SECRET 還是範例值（.env.example 的預設內容），任何人都能偽造登入 token，請改成 `openssl rand -base64 32` 產生的隨機值";
        if (rejectPlaceholderSecrets) {
            throw new IllegalStateException(message);
        }
        log.error("{}（設定 REJECT_PLACEHOLDER_SECRETS=true 可在這種情況下拒絕啟動）", message);
    }

    @EventListener(ApplicationReadyEvent.class)
    void warnWeakAdminPasswords() {
        try {
            List<String> weak = findWeakAdminUsernames();
            if (!weak.isEmpty()) {
                log.error("以下後台帳號仍在使用預設或和帳號相同的密碼，請立即到「帳號安全」更換：{}", weak);
            }
        } catch (RuntimeException e) {
            // 只是警告用，不能影響啟動
            log.warn("無法檢查後台帳號的預設密碼", e);
        }
    }

    static boolean isPlaceholderSecret(String secret) {
        if (secret == null) {
            return false;
        }
        String s = secret.toLowerCase(Locale.ROOT);
        return s.contains("change_this") || s.startsWith("dev-only");
    }

    /** 啟用中的後台帳號裡，密碼是 admin 或和帳號相同的 */
    List<String> findWeakAdminUsernames() {
        return adminRepository.findAll().stream()
                .filter(a -> a.getStatus() != null && a.getStatus() == 1)
                .filter(this::hasWeakPassword)
                .map(Admin::getUsername)
                .toList();
    }

    private boolean hasWeakPassword(Admin admin) {
        return passwordEncoder.matches(DEFAULT_ADMIN_PASSWORD, admin.getPassword())
                || passwordEncoder.matches(admin.getUsername(), admin.getPassword());
    }
}
