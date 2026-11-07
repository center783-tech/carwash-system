package com.carwash.service.impl;

import com.carwash.config.LineProperties;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.entity.Member;
import com.carwash.exception.BusinessException;
import com.carwash.repository.MemberRepository;
import com.carwash.service.LineLoginService;
import com.carwash.service.MemberService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LineLoginServiceImpl implements LineLoginService {

    private static final String AUTHORIZE_URL = "https://access.line.me/oauth2/v2.1/authorize";
    private static final String TOKEN_URL = "https://api.line.me/oauth2/v2.1/token";
    private static final String VERIFY_URL = "https://api.line.me/oauth2/v2.1/verify";

    private final LineProperties props;
    private final MemberRepository memberRepository;
    private final MemberService memberService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    private final RestClient restClient = RestClient.create();
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String buildAuthorizeUrl() {
        LineProperties.Login login = requireConfigured();
        String state = randomToken();
        String nonce = randomToken();
        stringRedisTemplate.opsForValue().set(RedisKeyConstants.lineLoginStateKey(state), nonce,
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
    @Transactional(readOnly = true)
    public LineLoginResult login(String code, String state) {
        LineProperties.Login login = requireConfigured();
        // state 只能用一次：取出同時刪除，避免同一組 code/state 被重放
        String nonce = stringRedisTemplate.opsForValue().getAndDelete(RedisKeyConstants.lineLoginStateKey(state));
        if (nonce == null) {
            throw new BusinessException("LINE 登入逾時或連結無效，請重新登入");
        }

        return resolveMember(verifyIdToken(exchangeIdToken(login, code), login.getChannelId(), nonce));
    }

    @Override
    public String getLiffId() {
        String liffId = props.getLogin().getLiffId();
        return StringUtils.hasText(liffId) ? liffId : null;
    }

    @Override
    @Transactional(readOnly = true)
    public LineLoginResult loginWithLiff(String idToken) {
        // 驗證 ID token 只需要 channel ID，不需要 secret；LIFF 拿到的 ID token 沒有 nonce
        String channelId = props.getLogin().getChannelId();
        if (getLiffId() == null || !StringUtils.hasText(channelId)) {
            throw new BusinessException("尚未設定 LINE LIFF 登入");
        }
        return resolveMember(verifyIdToken(idToken, channelId, null));
    }

    /** 已綁定的 LINE 帳號回傳會員；未綁定發一張綁定票券 */
    private LineLoginResult resolveMember(JsonNode profile) {
        String lineUserId = profile.path("sub").asText(null);
        if (!StringUtils.hasText(lineUserId)) {
            throw new BusinessException("無法取得 LINE 帳號資訊");
        }
        String displayName = profile.path("name").asText(null);
        String pictureUrl = profile.path("picture").asText(null);

        Member member = memberRepository.findByLineUserId(lineUserId).orElse(null);
        if (member != null) {
            if (member.getStatus() == 0) {
                throw new BusinessException("此帳號已被停用");
            }
            return new LineLoginResult(member, null, displayName, pictureUrl);
        }

        String ticket = randomToken();
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "lineUserId", lineUserId,
                    "displayName", displayName == null ? "" : displayName));
            stringRedisTemplate.opsForValue().set(RedisKeyConstants.lineBindTicketKey(ticket), json,
                    Duration.ofSeconds(RedisKeyConstants.LINE_BIND_TICKET_TTL_SECONDS));
        } catch (Exception e) {
            throw new BusinessException("LINE 登入失敗，請稍後再試");
        }
        return new LineLoginResult(null, ticket, displayName, pictureUrl);
    }

    @Override
    @Transactional
    public Member bindExisting(String ticket, String username, String password) {
        String lineUserId = readTicket(ticket);
        // 帳密驗證交給 MemberService，錯誤次數與帳號鎖定沿用一般登入
        Member member = memberService.login(username, password);
        if (StringUtils.hasText(member.getLineUserId())) {
            throw new BusinessException(member.getLineUserId().equals(lineUserId)
                    ? "此帳號已綁定這個 LINE" : "此帳號已綁定其他 LINE 帳號");
        }
        ensureLineNotBound(lineUserId);
        member.setLineUserId(lineUserId);
        Member saved = memberRepository.save(member);
        stringRedisTemplate.delete(RedisKeyConstants.lineBindTicketKey(ticket));
        return saved;
    }

    @Override
    @Transactional
    public Member registerAndBind(Member member, String ticket) {
        String lineUserId = readTicket(ticket);
        ensureLineNotBound(lineUserId);
        member.setLineUserId(lineUserId);
        Member saved = memberService.register(member);
        stringRedisTemplate.delete(RedisKeyConstants.lineBindTicketKey(ticket));
        return saved;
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

    private String readTicket(String ticket) {
        String json = StringUtils.hasText(ticket)
                ? stringRedisTemplate.opsForValue().get(RedisKeyConstants.lineBindTicketKey(ticket)) : null;
        if (json == null) {
            throw new BusinessException("綁定連結已失效，請重新使用 LINE 登入");
        }
        try {
            return objectMapper.readTree(json).path("lineUserId").asText();
        } catch (Exception e) {
            throw new BusinessException("綁定連結已失效，請重新使用 LINE 登入");
        }
    }

    private void ensureLineNotBound(String lineUserId) {
        if (memberRepository.findByLineUserId(lineUserId).isPresent()) {
            throw new BusinessException("此 LINE 帳號已綁定其他會員");
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
