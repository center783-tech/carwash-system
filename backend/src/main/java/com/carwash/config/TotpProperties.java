package com.carwash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 後台 TOTP 兩步驟驗證設定，對應 application.yml 的 security.totp.* */
@Data
@Component
@ConfigurationProperties(prefix = "security.totp")
public class TotpProperties {

    /** AES-256-GCM 金鑰（Base64，32 bytes），來自環境變數 TOTP_ENC_KEY；缺失或長度不對會讓應用程式啟動失敗 */
    private String encKey;
    /** true 時，尚未啟用 2FA 的總部 ADMIN 登入後只能使用設定相關端點 */
    private boolean requiredForAdmin = false;
    /** 驗證器 App 顯示的發行者名稱 */
    private String issuer = "CarwashAdmin";
    /** 連續錯誤幾次就鎖定 */
    private int maxFailedAttempts = 5;
    private int lockMinutes = 15;
    /** 登入第一步發的 challengeToken 有效秒數 */
    private int challengeTtlSeconds = 300;
    /** 同一個 IP、同一個帳號每分鐘最多嘗試驗證幾次 */
    private int ipLimitPerMinute = 20;
    private int accountLimitPerMinute = 10;
    /** 啟用時一次產生的備用碼組數 */
    private int backupCodeCount = 10;
}
