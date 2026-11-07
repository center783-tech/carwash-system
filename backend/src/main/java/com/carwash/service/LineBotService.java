package com.carwash.service;

/** LINE 官方帳號機器人：接收 Webhook 事件，文字訊息交給 Gemini 自動回覆 */
public interface LineBotService {

    /** 驗證 X-Line-Signature（HMAC-SHA256(channel secret, 原始 body) 的 Base64） */
    boolean verifySignature(byte[] body, String signature);

    /** 非同步處理 Webhook 事件，讓 Webhook 能立即回 200 給 LINE */
    void handleEventsAsync(byte[] body);
}
