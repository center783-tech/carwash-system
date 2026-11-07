package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * LINE 登入結果：
 * linked = true  → login 帶 JWT，前端直接完成登入；
 * linked = false → 此 LINE 帳號尚未綁定會員，前端拿 bindTicket 去綁定既有帳號或註冊新帳號。
 */
@Data
@AllArgsConstructor
public class LineLoginResponse {
    private boolean linked;
    private LoginResponse login;
    private String bindTicket;
    private String displayName;
    private String pictureUrl;

    public static LineLoginResponse linked(LoginResponse login) {
        return new LineLoginResponse(true, login, null, null, null);
    }

    public static LineLoginResponse unlinked(String bindTicket, String displayName, String pictureUrl) {
        return new LineLoginResponse(false, null, bindTicket, displayName, pictureUrl);
    }
}
