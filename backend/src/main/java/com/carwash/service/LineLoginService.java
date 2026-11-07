package com.carwash.service;

import com.carwash.entity.Member;

/**
 * LINE 登入（OAuth 2.1 / OpenID Connect）：
 * 1. 前端取得授權網址並導到 LINE；2. LINE 導回前端 /line-callback?code&state；
 * 3. 前端把 code / state 交給後端換 token、驗證 ID token 取得 LINE userId。
 * 已綁定的 LINE 帳號直接登入；未綁定則發一張短效票券，讓使用者綁定既有帳號或註冊新帳號。
 */
public interface LineLoginService {

    /** 產生 LINE 授權頁網址，state / nonce 存 Redis 防 CSRF 與重放 */
    String buildAuthorizeUrl();

    /** 用授權碼登入：已綁定回傳會員；未綁定回傳 null，並由 result 帶出綁定票券 */
    LineLoginResult login(String code, String state);

    /** LIFF App ID，未設定為 null（前端據此決定要不要啟用 LIFF 自動登入） */
    String getLiffId();

    /** LIFF 登入：前端用 liff.getIDToken() 取得 ID token，後端驗證後同樣回傳會員或綁定票券 */
    LineLoginResult loginWithLiff(String idToken);

    /** 以既有會員帳密綁定 LINE（帳密錯誤次數沿用一般登入的鎖定機制） */
    Member bindExisting(String ticket, String username, String password);

    /** 註冊新會員並同時綁定 LINE */
    Member registerAndBind(Member member, String ticket);

    record LineLoginResult(Member member, String bindTicket, String displayName, String pictureUrl) {
    }
}
