package com.carwash.service;

import com.carwash.entity.Member;

/**
 * Google 登入（OAuth 2.0 / OpenID Connect）：
 * 1. 前端取得授權網址並導到 Google；2. Google 導回前端 /google-callback?code&state；
 * 3. 前端把 code / state 交給後端換 token、驗證 ID token 取得 Google 帳號。
 * Google 帳號就是會員帳號：第一次登入自動建立會員（Email、姓名、大頭照取自 Google），之後直接登入。
 */
public interface GoogleLoginService {

    /** 產生 Google 授權頁網址，state / nonce 存 Redis 防 CSRF 與重放 */
    String buildAuthorizeUrl(Long branchId);

    /** 用授權碼登入，回傳對應的會員（第一次登入會自動建立） */
    Member login(String code, String state);
}
