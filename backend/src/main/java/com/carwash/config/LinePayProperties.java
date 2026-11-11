package com.carwash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** LINE Pay 線上付款（v3）設定，對應 application.yml 的 linepay.*（Channel Secret 請放 .env，不要進版控） */
@Data
@Component
@ConfigurationProperties(prefix = "linepay")
public class LinePayProperties {

    /** LINE Pay 商家後台 → 管理付款連結 → 管理連結金鑰 的 Channel ID */
    private String channelId;

    /** 同上的 Channel Secret Key，用來產生 X-LINE-Authorization 簽章 */
    private String channelSecret;

    /** API 網址；Sandbox https://sandbox-api-pay.line.me，正式 https://api-pay.line.me */
    private String apiUrl;

    /** 使用者在 LINE Pay 授權付款後，瀏覽器被導回的後端網址（會帶 transactionId、orderId）；空白時由 app.base-url 的網域推算 */
    private String confirmUrl;

    /** 使用者在 LINE Pay 付款頁按取消後，瀏覽器被導回的後端網址；空白時由 app.base-url 的網域推算 */
    private String cancelUrl;
}
