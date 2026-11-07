package com.carwash.service.impl;

import com.carwash.config.GeminiProperties;
import com.carwash.exception.BusinessException;
import com.carwash.service.GeminiService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiServiceImpl implements GeminiService {

    private static final String API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent";

    private final GeminiProperties props;
    private final ObjectMapper objectMapper;

    // LINE 的 replyToken 約一分鐘內有效，Gemini 太慢就放棄，改回固定訊息
    private final RestClient restClient = RestClient.builder()
            .requestFactory(timeoutFactory())
            .build();

    @Override
    public String generate(String systemPrompt, List<ChatTurn> history) {
        if (!StringUtils.hasText(props.getApiKey())) {
            throw new BusinessException("尚未設定 Gemini API Key");
        }

        ObjectNode body = objectMapper.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", systemPrompt);
        ArrayNode contents = body.putArray("contents");
        for (ChatTurn turn : history) {
            ObjectNode content = contents.addObject();
            content.put("role", turn.role());
            content.putArray("parts").addObject().put("text", turn.text());
        }
        body.putObject("generationConfig").put("maxOutputTokens", props.getMaxOutputTokens());

        try {
            String json = restClient.post()
                    .uri(API_URL, props.getModel())
                    .header("x-goog-api-key", props.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(body))
                    .retrieve()
                    .body(String.class);
            return extractText(objectMapper.readTree(json));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Gemini API 呼叫失敗：{}", e.getMessage());
            throw new BusinessException("Gemini 回覆失敗");
        }
    }

    /** 回覆可能拆成多個 part，全部串起來；被安全機制擋下時沒有 text */
    private String extractText(JsonNode root) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : root.path("candidates").path(0).path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                sb.append(part.path("text").asText(""));
            }
        }
        String text = sb.toString().trim();
        if (text.isEmpty()) {
            log.warn("Gemini 沒有回覆內容：{}", root.path("candidates").path(0).path("finishReason").asText());
            throw new BusinessException("Gemini 沒有回覆內容");
        }
        return text;
    }

    private static SimpleClientHttpRequestFactory timeoutFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(25));
        return factory;
    }
}
