package com.carwash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Google 登入設定，對應 application.yml 的 google.*（金鑰請放 .env，不要進版控）。
 * 到 Google Cloud Console → API 和服務 → 憑證 建立「OAuth 用戶端 ID」（網頁應用程式）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "google")
public class GoogleProperties {

    /** OAuth 用戶端 ID（xxx.apps.googleusercontent.com） */
    private String clientId;
    /** OAuth 用戶端密鑰 */
    private String clientSecret;
    /** 授權完成後導回的前端網址，必須和 Google Cloud Console「已授權的重新導向 URI」完全一致 */
    private String redirectUri;
}
