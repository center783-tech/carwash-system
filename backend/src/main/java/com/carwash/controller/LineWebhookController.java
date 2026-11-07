package com.carwash.controller;

import com.carwash.service.LineBotService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LINE Messaging API Webhook（公開端點，靠 X-Line-Signature 驗證來源）。
 * LINE Developers 後台的 Webhook URL 設為 https://{網域}/api/line/webhook，並開啟 Use webhook。
 */
@Tag(name = "LINE 機器人", description = "LINE 官方帳號 Webhook，文字訊息交由 Gemini 自動回覆")
@RestController
@RequestMapping("/api/line")
@RequiredArgsConstructor
public class LineWebhookController {

    private final LineBotService lineBotService;

    /** 簽章要對「原始位元組」計算，所以用 byte[] 接，不能先轉成物件 */
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestBody byte[] body,
                                        @RequestHeader(value = "X-Line-Signature", required = false) String signature) {
        if (!lineBotService.verifySignature(body, signature)) {
            return ResponseEntity.badRequest().build();
        }
        lineBotService.handleEventsAsync(body);
        return ResponseEntity.ok().build();
    }
}
