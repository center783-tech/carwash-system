package com.carwash.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * TOTP 相關事件的稽核紀錄（啟用、停用、驗證成功／失敗、鎖定、備用碼使用、重置）。
 * 專案沒有 audit 資料表，沿用 logger，名稱固定為 TOTP_AUDIT 方便過濾。
 * 只記事件、帳號與 IP，絕對不可傳入驗證碼、備用碼或密鑰。
 */
@Component
public class TotpAuditLog {

    private static final Logger AUDIT = LoggerFactory.getLogger("TOTP_AUDIT");

    public void record(String event, Long adminId, String username, String ip) {
        AUDIT.info("event={} adminId={} username={} ip={}", event, adminId, username, ip);
    }

    public void record(String event, Long adminId, String username, String ip, String detail) {
        AUDIT.info("event={} adminId={} username={} ip={} detail={}", event, adminId, username, ip, detail);
    }
}
