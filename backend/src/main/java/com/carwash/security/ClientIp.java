package com.carwash.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 取得呼叫端 IP（頻率限制與稽核紀錄用）。
 * 後端在 Nginx 後面，Nginx 用 $proxy_add_x_forwarded_for 把它看到的來源 IP 加在 X-Forwarded-For 最後面，
 * 前面的值是用戶端自己填的、可以偽造，所以只信最後一個。後端的 8081 不可直接對外開放。
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] parts = forwarded.split(",");
            String last = parts[parts.length - 1].trim();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return request.getRemoteAddr();
    }
}
