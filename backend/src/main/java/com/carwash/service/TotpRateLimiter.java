package com.carwash.service;

import com.carwash.config.TotpProperties;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 驗證碼端點的頻率限制：同一個 IP、同一個帳號每分鐘各有上限（固定時間窗）。
 * 和 LoginAttemptService 一樣，Redis 掛掉時放行只記 log；帳號層另有資料庫的鎖定把關。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TotpRateLimiter {

    private final StringRedisTemplate stringRedisTemplate;
    private final TotpProperties properties;

    public void check(String ip, Long adminId) {
        boolean ipOk = hit(RedisKeyConstants.totpRateKey("ip", ip), properties.getIpLimitPerMinute());
        boolean accountOk = hit(RedisKeyConstants.totpRateKey("admin", String.valueOf(adminId)),
                properties.getAccountLimitPerMinute());
        if (!ipOk || !accountOk) {
            throw new BusinessException("嘗試次數過多，請稍後再試");
        }
    }

    private boolean hit(String key, int limit) {
        try {
            Long count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, Duration.ofSeconds(60));
            }
            return count == null || count <= limit;
        } catch (DataAccessException e) {
            log.warn("無法記錄 TOTP 嘗試次數，略過頻率限制", e);
            return true;
        }
    }
}
