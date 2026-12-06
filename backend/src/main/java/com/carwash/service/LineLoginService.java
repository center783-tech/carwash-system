package com.carwash.service;

import com.carwash.entity.Member;

/**
 * LINE 登入（OAuth 2.1 / OpenID Connect）：
 * 1. 前端取得授權網址並導到 LINE；2. LINE 導回前端 /line-callback?code&state；
 * 3. 前端把 code / state 交給後端換 token、驗證 ID token 取得 LINE userId。
 * LINE 帳號就是會員帳號：第一次登入時自動建立會員（帳號 line_xxx、姓名與大頭照取自 LINE），之後直接登入。
 */
public interface LineLoginService {

    /** 產生 LINE 授權頁網址，state / nonce 存 Redis 防 CSRF 與重放 */
    String buildAuthorizeUrl(Long branchId);

    /** 用授權碼登入，回傳對應的會員（第一次登入會自動建立） */
    Member login(String code, String state);

    /** LIFF App ID，未設定為 null（前端據此決定要不要啟用 LIFF 自動登入） */
    String getLiffId();

    /** LIFF 登入：前端用 liff.getIDToken() 取得 ID token，後端驗證後回傳會員（第一次登入會自動建立） */
    Member loginWithLiff(String idToken, Long branchId);
}
