package com.carwash.service;

import com.carwash.config.LinePayProperties;
import com.carwash.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

/**
 * 呼叫 LINE Pay 線上付款 API v3。
 * LINE Pay 不用加解密，而是每次請求都帶 HMAC-SHA256 簽章：
 * X-LINE-Authorization = Base64(HmacSHA256(ChannelSecret, ChannelSecret + URI + 內容 + nonce))，
 * POST 的「內容」是 JSON 本文，GET 的「內容」是 query string（沒有就是空字串）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LinePayClient {

    private final LinePayProperties props;
    private final ObjectMapper objectMapper;

    /** LINE Pay 官方要求 Confirm 的讀取逾時至少 40 秒；太短會在其實已扣款時誤判失敗 */
    private final RestClient restClient = RestClient.builder().requestFactory(timeoutFactory()).build();

    private static JdkClientHttpRequestFactory timeoutFactory() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(60));
        return factory;
    }

    /** POST JSON 到 LINE Pay；uri 例如 /v3/payments/request，回傳完整回應（含 returnCode） */
    public JsonNode post(String uri, Object body) {
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("LINE Pay 請求內容轉 JSON 失敗", e);
        }
        String nonce = UUID.randomUUID().toString();
        String text = send(restClient.post()
                .uri(props.getApiUrl() + uri)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(h -> {
                    h.set("X-LINE-ChannelId", props.getChannelId());
                    h.set("X-LINE-Authorization-Nonce", nonce);
                    h.set("X-LINE-Authorization", signature(props.getChannelSecret(), uri, json, nonce));
                })
                .body(json), uri);
        return parse(text, uri);
    }

    /** GET LINE Pay（不帶 query string） */
    public JsonNode get(String uri) {
        String nonce = UUID.randomUUID().toString();
        String text = send(restClient.get()
                .uri(props.getApiUrl() + uri)
                .headers(h -> {
                    h.set("X-LINE-ChannelId", props.getChannelId());
                    h.set("X-LINE-Authorization-Nonce", nonce);
                    h.set("X-LINE-Authorization", signature(props.getChannelSecret(), uri, "", nonce));
                }), uri);
        return parse(text, uri);
    }

    /** Base64(HmacSHA256(channelSecret, channelSecret + uri + content + nonce)) */
    public static String signature(String channelSecret, String uri, String content, String nonce) {
        if (channelSecret == null || channelSecret.isBlank()) {
            throw new BusinessException("LINE Pay 尚未設定 Channel Secret");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(channelSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((channelSecret + uri + content + nonce).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("LINE Pay 簽章失敗", e);
        }
    }

    private String send(RestClient.RequestHeadersSpec<?> request, String uri) {
        try {
            return request.retrieve().body(String.class);
        } catch (Exception e) {
            log.warn("呼叫 LINE Pay 失敗 uri={}", uri, e);
            throw new BusinessException("無法連線 LINE Pay，請稍後再試");
        }
    }

    private JsonNode parse(String text, String uri) {
        try {
            return objectMapper.readTree(text);
        } catch (Exception e) {
            log.warn("LINE Pay 回應不是 JSON uri={} body={}", uri, text);
            throw new BusinessException("解析 LINE Pay 回應失敗");
        }
    }
}
