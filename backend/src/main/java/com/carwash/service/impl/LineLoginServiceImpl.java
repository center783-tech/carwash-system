package com.carwash.service.impl;

import com.carwash.config.LineProperties;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.entity.Member;
import com.carwash.exception.BusinessException;
import com.carwash.repository.MemberRepository;
import com.carwash.service.LineLoginService;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class LineLoginServiceImpl implements LineLoginService {

    private static final String AUTHORIZE_URL = "https://access.line.me/oauth2/v2.1/authorize";
    private static final String TOKEN_URL = "https://api.line.me/oauth2/v2.1/token";
    private static final String VERIFY_URL = "https://api.line.me/oauth2/v2.1/verify";

    /** LINE 自動建立的會員帳號前綴，例如 line_3fa2b9c1d0 */
    private static final String USERNAME_PREFIX = "line_";

    private final LineProperties props;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;
    private final com.carwash.service.BranchService branchService;
    private final ObjectMapper objectMapper;

    private final RestClient restClient = RestClient.create();
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String buildAuthorizeUrl(Long branchId) {
        LineProperties.Login login = requireConfigured();
        // 會員帳號每間分店各自獨立：登入的分店跟 state 一起存在伺服器，不經過瀏覽器，沒辦法被竄改
        Long branch = branchService.requireActive(branchId).getId();
        String state = randomToken();
        String nonce = randomToken();
        stringRedisTemplate.opsForValue().set(RedisKeyConstants.lineLoginStateKey(state), nonce + "|" + branch,
                Duration.ofSeconds(RedisKeyConstants.LINE_LOGIN_STATE_TTL_SECONDS));

        return UriComponentsBuilder.fromUriString(AUTHORIZE_URL)
                .queryParam("response_type", "code")
                .queryParam("client_id", login.getChannelId())
                .queryParam("redirect_uri", login.getRedirectUri())
                .queryParam("state", state)
                .queryParam("scope", "profile openid")
                .queryParam("nonce", nonce)
                // 授權畫面順便提示加入官方帳號好友（需在 LINE Login channel 連結 Messaging API 的官方帳號）
                .queryParam("bot_prompt", "normal")
                .encode()
                .build()
                .toUriString();
    }

    @Override
    public Member login(String code, String state) {
        LineProperties.Login login = requireConfigured();
        // state 只能用一次：取出同時刪除，避免同一組 code/state 被重放
        String saved = stringRedisTemplate.opsForValue().getAndDelete(RedisKeyConstants.lineLoginStateKey(state));
        if (saved == null) {
            throw new BusinessException("LINE 登入逾時或連結無效，請重新登入");
        }
        String nonce = saved.substring(0, saved.lastIndexOf('|'));
        Long branchId = Long.valueOf(saved.substring(saved.lastIndexOf('|') + 1));
        return findOrCreateMember(verifyIdToken(exchangeIdToken(login, code), login.getChannelId(), nonce), branchId);
    }

    @Override
    public String getLiffId() {
        String liffId = props.getLogin().getLiffId();
        return StringUtils.hasText(liffId) ? liffId : null;
    }

    @Override
    public Member loginWithLiff(String idToken, Long branchId) {
        // 驗證 ID token 只需要 channel ID，不需要 secret；LIFF 拿到的 ID token 沒有 nonce
        String channelId = props.getLogin().getChannelId();
        if (getLiffId() == null || !StringUtils.hasText(channelId)) {
            throw new BusinessException("尚未設定 LINE LIFF 登入");
        }
        return findOrCreateMember(verifyIdToken(idToken, channelId, null), branchService.requireActive(branchId).getId());
    }

    /** LINE 帳號已有會員就直接登入；第一次登入自動建立會員 */
    private Member findOrCreateMember(JsonNode profile, Long branchId) {
        String lineUserId = profile.path("sub").asText(null);
        if (!StringUtils.hasText(lineUserId)) {
            throw new BusinessException("無法取得 LINE 帳號資訊");
        }

        Member member = memberRepository.findByBranchIdAndLineUserId(branchId, lineUserId).orElse(null);
        if (member != null) {
            if (member.getStatus() == 0) {
                throw new BusinessException("此帳號已被停用");
            }
            return member;
        }

        // Email / 手機 LINE 不提供，留空讓會員之後在個人資料補填；
        // 密碼給一組沒人知道的隨機值，這種帳號只能用 LINE 登入
        Member created = Member.builder()
                .branchId(branchId)
                .username(newUsername(branchId, lineUserId))
                .password(passwordEncoder.encode(randomToken()))
                .realName(truncate(profile.path("name").asText(null), 50))
                .avatarUrl(truncate(profile.path("picture").asText(null), 500))
                .lineUserId(lineUserId)
                .status(1)
                .build();
        return memberRepository.save(created);
    }

    /** 帳號取 LINE userId 的前 10 碼（U 開頭後面是 32 碼十六進位）；萬一撞名就用完整 userId */
    private String newUsername(Long branchId, String lineUserId) {
        String shortId = lineUserId.length() > 11 ? lineUserId.substring(1, 11) : lineUserId;
        String username = USERNAME_PREFIX + shortId.toLowerCase();
        return memberRepository.existsByBranchIdAndUsername(branchId, username) ? USERNAME_PREFIX + lineUserId : username;
    }

    // ------------------------------------------------------------------ LINE API

    /** 用授權碼向 LINE 換 token，只需要裡面的 ID token */
    private String exchangeIdToken(LineProperties.Login login, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", login.getRedirectUri());
        form.add("client_id", login.getChannelId());
        form.add("client_secret", login.getChannelSecret());
        String idToken = postForm(TOKEN_URL, form).path("id_token").asText(null);
        if (!StringUtils.hasText(idToken)) {
            throw new BusinessException("LINE 登入失敗，請重新登入");
        }
        return idToken;
    }

    /** 交給 LINE 驗證 ID token（簽章、效期、client_id、nonce），通過後回傳使用者資料 */
    private JsonNode verifyIdToken(String idToken, String channelId, String nonce) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("id_token", idToken);
        form.add("client_id", channelId);
        if (nonce != null) {
            form.add("nonce", nonce);
        }
        return postForm(VERIFY_URL, form);
    }

    private JsonNode postForm(String url, MultiValueMap<String, String> form) {
        try {
            String body = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(body);
        } catch (RestClientException e) {
            log.warn("LINE 登入 API 呼叫失敗 url={} : {}", url, e.getMessage());
            throw new BusinessException("LINE 登入失敗，請重新登入");
        } catch (Exception e) {
            throw new BusinessException("LINE 登入失敗，請重新登入");
        }
    }

    // ------------------------------------------------------------------ 工具

    private LineProperties.Login requireConfigured() {
        LineProperties.Login login = props.getLogin();
        if (!StringUtils.hasText(login.getChannelId()) || !StringUtils.hasText(login.getChannelSecret())) {
            throw new BusinessException("尚未設定 LINE 登入");
        }
        return login;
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
