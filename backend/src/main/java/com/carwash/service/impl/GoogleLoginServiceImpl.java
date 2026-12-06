package com.carwash.service.impl;

import com.carwash.config.GoogleProperties;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.entity.Member;
import com.carwash.exception.BusinessException;
import com.carwash.repository.MemberRepository;
import com.carwash.service.GoogleLoginService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class GoogleLoginServiceImpl implements GoogleLoginService {

    private static final String AUTHORIZE_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    /** 由 Google 驗證 ID token 的簽章與效期，回傳其中的欄位 */
    private static final String TOKEN_INFO_URL = "https://oauth2.googleapis.com/tokeninfo";
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    /** Google 自動建立的會員帳號前綴，例如 google_1029384756 */
    private static final String USERNAME_PREFIX = "google_";

    private final GoogleProperties props;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;
    private final com.carwash.service.BranchService branchService;
    private final ObjectMapper objectMapper;

    private final RestClient restClient = RestClient.create();
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String buildAuthorizeUrl(Long branchId) {
        requireConfigured();
        Long branch = branchService.requireActive(branchId).getId();
        String state = randomToken();
        String nonce = randomToken();
        // 和 LINE 登入共用同一個 TTL：授權頁 10 分鐘內要完成
        stringRedisTemplate.opsForValue().set(RedisKeyConstants.googleLoginStateKey(state), nonce + "|" + branch,
                Duration.ofSeconds(RedisKeyConstants.LINE_LOGIN_STATE_TTL_SECONDS));

        return UriComponentsBuilder.fromUriString(AUTHORIZE_URL)
                .queryParam("response_type", "code")
                .queryParam("client_id", props.getClientId())
                .queryParam("redirect_uri", props.getRedirectUri())
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("nonce", nonce)
                // 有多個 Google 帳號時讓使用者選要用哪一個
                .queryParam("prompt", "select_account")
                .encode()
                .build()
                .toUriString();
    }

    @Override
    public Member login(String code, String state) {
        requireConfigured();
        // state 只能用一次：取出同時刪除，避免同一組 code/state 被重放
        String saved = stringRedisTemplate.opsForValue().getAndDelete(RedisKeyConstants.googleLoginStateKey(state));
        if (saved == null) {
            throw new BusinessException("Google 登入逾時或連結無效，請重新登入");
        }
        String nonce = saved.substring(0, saved.lastIndexOf('|'));
        Long branchId = Long.valueOf(saved.substring(saved.lastIndexOf('|') + 1));
        return findOrCreateMember(verifyIdToken(exchangeIdToken(code), nonce), branchId);
    }

    /** Google 帳號已有會員就直接登入；第一次登入自動建立會員 */
    private Member findOrCreateMember(JsonNode claims, Long branchId) {
        String sub = claims.path("sub").asText(null);
        if (!StringUtils.hasText(sub)) {
            throw new BusinessException("無法取得 Google 帳號資訊");
        }

        Member member = memberRepository.findByBranchIdAndGoogleSub(branchId, sub).orElse(null);
        if (member != null) {
            if (member.getStatus() == 0) {
                throw new BusinessException("此帳號已被停用");
            }
            return member;
        }

        String email = claims.path("email").asText(null);
        if (!StringUtils.hasText(email) || !"true".equals(claims.path("email_verified").asText())) {
            throw new BusinessException("此 Google 帳號的 Email 尚未驗證，無法登入");
        }
        // 註冊時沒有驗證 Email，不能憑 Email 自動合併到既有帳號：
        // 否則有人先用別人的 Gmail 註冊並設密碼，等本人用 Google 登入後就能用密碼登入本人的帳號
        if (memberRepository.existsByBranchIdAndEmail(branchId, email)) {
            throw new BusinessException("此 Gmail 已註冊為會員，請使用原本的帳號密碼登入");
        }

        // 密碼給一組沒人知道的隨機值；之後想用密碼登入可走「忘記密碼」寄信到這個 Gmail 重設
        Member created = Member.builder()
                .branchId(branchId)
                .username(USERNAME_PREFIX + sub)
                .password(passwordEncoder.encode(randomToken()))
                .email(email)
                .realName(truncate(claims.path("name").asText(null), 50))
                .avatarUrl(truncate(claims.path("picture").asText(null), 500))
                .googleSub(sub)
                .status(1)
                .build();
        return memberRepository.save(created);
    }

    // ------------------------------------------------------------------ Google API

    /** 用授權碼向 Google 換 token，只需要裡面的 ID token */
    private String exchangeIdToken(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", props.getRedirectUri());
        form.add("client_id", props.getClientId());
        form.add("client_secret", props.getClientSecret());
        String idToken;
        try {
            String body = restClient.post()
                    .uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            idToken = objectMapper.readTree(body).path("id_token").asText(null);
        } catch (RestClientException e) {
            log.warn("Google token API 呼叫失敗：{}", e.getMessage());
            throw new BusinessException("Google 登入失敗，請重新登入");
        } catch (Exception e) {
            throw new BusinessException("Google 登入失敗，請重新登入");
        }
        if (!StringUtils.hasText(idToken)) {
            throw new BusinessException("Google 登入失敗，請重新登入");
        }
        return idToken;
    }

    /** 簽章與效期交給 Google 驗證；發給誰（aud）、誰發的（iss）、nonce 自己再比對 */
    private JsonNode verifyIdToken(String idToken, String nonce) {
        JsonNode claims;
        try {
            String body = restClient.get()
                    .uri(UriComponentsBuilder.fromUriString(TOKEN_INFO_URL)
                            .queryParam("id_token", idToken).build().toUri())
                    .retrieve()
                    .body(String.class);
            claims = objectMapper.readTree(body);
        } catch (RestClientException e) {
            log.warn("Google ID token 驗證失敗：{}", e.getMessage());
            throw new BusinessException("Google 登入失敗，請重新登入");
        } catch (Exception e) {
            throw new BusinessException("Google 登入失敗，請重新登入");
        }
        if (!props.getClientId().equals(claims.path("aud").asText())
                || !ISSUERS.contains(claims.path("iss").asText())
                || !nonce.equals(claims.path("nonce").asText())) {
            throw new BusinessException("Google 登入驗證失敗，請重新登入");
        }
        return claims;
    }

    // ------------------------------------------------------------------ 工具

    private void requireConfigured() {
        if (!StringUtils.hasText(props.getClientId()) || !StringUtils.hasText(props.getClientSecret())) {
            throw new BusinessException("尚未設定 Google 登入");
        }
    }

    private static String truncate(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    private String randomToken() {
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
