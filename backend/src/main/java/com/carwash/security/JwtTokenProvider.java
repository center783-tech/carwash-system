package com.carwash.security;

import com.carwash.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.function.Function;

@Component
public class JwtTokenProvider {

    /**
     * application.yml 中的 jwt.secret，長度至少 32 bytes（256 bits）才符合 HS256 要求。
     * 範例：用 `openssl rand -base64 32` 產生一組隨機字串。
     */
    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expiration-ms}")
    private long expirationMs;

    /** 後台帳號（ADMIN / STAFF）權限較大，token 有效期比會員短 */
    @Value("${jwt.admin-expiration-ms:28800000}")
    private long adminExpirationMs;

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    public String generateToken(UserPrincipal principal) {
        Date now = new Date();
        long ttl = SecurityConstants.ROLE_MEMBER.equals(principal.getRole()) ? expirationMs : adminExpirationMs;
        Date expiry = new Date(now.getTime() + ttl);

        return Jwts.builder()
                .subject(principal.getUsername())
                .claim(SecurityConstants.CLAIM_USER_ID, principal.getId())
                .claim(SecurityConstants.CLAIM_ROLE, principal.getRole())
                .claim(SecurityConstants.CLAIM_BRANCH_ID, principal.getBranchId())
                .claim(SecurityConstants.CLAIM_SCOPE, SecurityConstants.SCOPE_FULL)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey())
                .compact();
    }

    /**
     * 後台帳號密碼通過、但還要輸入 TOTP 驗證碼時發的暫時 token。
     * scope 是 totp_pending，JwtAuthenticationFilter 不會用它建立登入狀態，所以除了 /api/admin/totp/verify 之外什麼都用不了。
     */
    public String generateChallengeToken(UserPrincipal principal, int ttlSeconds) {
        Date now = new Date();
        return Jwts.builder()
                .subject(principal.getUsername())
                .claim(SecurityConstants.CLAIM_USER_ID, principal.getId())
                .claim(SecurityConstants.CLAIM_ROLE, principal.getRole())
                .claim(SecurityConstants.CLAIM_SCOPE, SecurityConstants.SCOPE_TOTP_PENDING)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlSeconds * 1000L))
                .signWith(signingKey())
                .compact();
    }

    /** 正式 token（含舊版沒有 scope 欄位的 token）才算 full */
    public boolean isFullToken(String token) {
        String scope = extractClaim(token, claims -> claims.get(SecurityConstants.CLAIM_SCOPE, String.class));
        return scope == null || SecurityConstants.SCOPE_FULL.equals(scope);
    }

    /** 驗證 TOTP 第二步用：token 有效且 scope 是 totp_pending 才回傳後台帳號 id，否則回傳 null */
    public Long parseChallengeAdminId(String token) {
        try {
            Claims claims = extractAllClaims(token);
            if (!claims.getExpiration().after(new Date())
                    || !SecurityConstants.SCOPE_TOTP_PENDING.equals(claims.get(SecurityConstants.CLAIM_SCOPE, String.class))) {
                return null;
            }
            return claims.get(SecurityConstants.CLAIM_USER_ID, Long.class).longValue();
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public String getUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String getRole(String token) {
        return extractClaim(token, claims -> claims.get(SecurityConstants.CLAIM_ROLE, String.class));
    }

    public Long getUserId(String token) {
        return extractClaim(token, claims -> claims.get(SecurityConstants.CLAIM_USER_ID, Long.class).longValue());
    }

    public boolean isValid(String token)  {
        try {
            Claims claims = extractAllClaims(token);
            return claims.getExpiration().after(new Date());
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
