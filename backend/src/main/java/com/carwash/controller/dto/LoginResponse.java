package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginResponse {
    private String token;
    private String tokenType;
    private Long userId;
    private String username;
    private String role;
    /** 所屬分店；總部 ADMIN 為 null */
    private Long branchId;
    /** 後台帳號啟用 TOTP 時為 TOTP_REQUIRED（此時沒有 token，只有 challengeToken）；其餘為 null */
    private String status;
    private String challengeToken;
    /** true 表示依政策必須先完成 TOTP 設定（此時 token 只能呼叫設定相關端點） */
    private Boolean totpSetupRequired;

    public static final String STATUS_TOTP_REQUIRED = "TOTP_REQUIRED";

    public static LoginResponse of(String token, Long userId, String username, String role) {
        return new LoginResponse(token, "Bearer", userId, username, role, null, null, null, null);
    }

    public static LoginResponse of(String token, Long userId, String username, String role, Long branchId) {
        return new LoginResponse(token, "Bearer", userId, username, role, branchId, null, null, null);
    }

    /** 帳密正確但還要第二步：不發正式 token */
    public static LoginResponse totpRequired(String challengeToken, Long userId, String username, String role, Long branchId) {
        return new LoginResponse(null, "Bearer", userId, username, role, branchId, STATUS_TOTP_REQUIRED, challengeToken, null);
    }

    public LoginResponse withTotpSetupRequired() {
        this.totpSetupRequired = true;
        return this;
    }
}
