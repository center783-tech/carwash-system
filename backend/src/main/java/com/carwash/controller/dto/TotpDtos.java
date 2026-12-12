package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

import java.util.List;

/** TOTP 相關端點的請求與回應；驗證碼、密鑰、備用碼都不要出現在 log（toString 已排除） */
public final class TotpDtos {

    private TotpDtos() {
    }

    @Data
    public static class VerifyRequest {
        @NotBlank(message = "登入已逾時，請重新登入")
        @ToString.Exclude
        private String challengeToken;

        /** 6 位數驗證碼，或備用碼 */
        @NotBlank(message = "請輸入驗證碼")
        @Size(max = 32, message = "驗證碼格式錯誤")
        @ToString.Exclude
        private String code;
    }

    @Data
    public static class CodeRequest {
        @NotBlank(message = "請輸入驗證碼")
        @Size(max = 32, message = "驗證碼格式錯誤")
        @ToString.Exclude
        private String code;
    }

    @Data
    public static class PasswordCodeRequest {
        @NotBlank(message = "請輸入密碼")
        @ToString.Exclude
        private String password;

        @NotBlank(message = "請輸入驗證碼")
        @Size(max = 32, message = "驗證碼格式錯誤")
        @ToString.Exclude
        private String code;
    }

    @Data
    @AllArgsConstructor
    public static class SetupResponse {
        /** otpauth:// URI，QR code 的內容 */
        @ToString.Exclude
        private String otpauthUri;
        /** QR code PNG（Base64，不含 data: 前綴） */
        @ToString.Exclude
        private String qrCodeBase64;
        /** 純文字密鑰，無法掃描時手動輸入 */
        @ToString.Exclude
        private String secret;
    }

    @Data
    @AllArgsConstructor
    public static class BackupCodesResponse {
        /** 只會顯示這一次，之後資料庫只剩雜湊 */
        @ToString.Exclude
        private List<String> backupCodes;
    }

    @Data
    @AllArgsConstructor
    public static class StatusResponse {
        private boolean enabled;
        /** 這個帳號是否必須啟用（security.totp.required-for-admin 且為總部 ADMIN） */
        private boolean required;
        private int backupCodesRemaining;
    }
}
