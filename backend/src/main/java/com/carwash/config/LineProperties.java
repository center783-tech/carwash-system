package com.carwash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * LINE 設定，對應 application.yml 的 line.*（金鑰請放 .env，不要進版控）。
 * LINE 登入與 Messaging API（機器人）在 LINE Developers 是兩個不同的 channel，各自有一組 ID / Secret；
 * 兩個 channel 要建在同一個 Provider 底下，同一位使用者拿到的 userId 才會相同。
 */
@Data
@Component
@ConfigurationProperties(prefix = "line")
public class LineProperties {

    private Login login = new Login();
    private Bot bot = new Bot();

    @Data
    public static class Login {
        /** LINE Login channel 的 Channel ID */
        private String channelId;
        /** LINE Login channel 的 Channel secret */
        private String channelSecret;
        /** 授權完成後導回的前端網址，必須和 LINE Developers 後台登記的 Callback URL 完全一致 */
        private String redirectUri;
        /** 建在這個 LINE Login channel 底下的 LIFF App ID；在 LINE App 裡開網站時用來免跳轉自動登入 */
        private String liffId;
    }

    @Data
    public static class Bot {
        /** Messaging API channel 的 Channel secret，用來驗證 Webhook 簽章 */
        private String channelSecret;
        /** Messaging API channel 的長效 Channel access token，用來呼叫回覆 API */
        private String channelAccessToken;
    }
}
