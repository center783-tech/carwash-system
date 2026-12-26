package com.carwash.service.impl;

import com.carwash.config.LineProperties;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.constant.ShiftPeriod;
import com.carwash.entity.ServiceItem;
import com.carwash.service.GeminiService;
import com.carwash.service.GeminiService.ChatTurn;
import com.carwash.service.LineBotAnswers;
import com.carwash.service.LineBotService;
import com.carwash.service.LineBotTopic;
import com.carwash.service.ServiceItemService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LineBotServiceImpl implements LineBotService {

    private static final String REPLY_URL = "https://api.line.me/v2/bot/message/reply";
    private static final String LOADING_URL = "https://api.line.me/v2/bot/chat/loading/start";

    /** LINE 單則文字訊息上限 5000 字 */
    private static final int LINE_TEXT_LIMIT = 5000;
    /** 使用者訊息太長就截斷，避免浪費 Gemini 額度 */
    private static final int USER_TEXT_LIMIT = 500;

    private static final String FALLBACK_REPLY = "抱歉，小幫手暫時無法回覆這個問題，請稍後再試。常見問題可以點下方按鈕查看 🙏";
    private static final String NON_TEXT_REPLY = "目前小幫手只看得懂文字訊息喔，請用文字描述您的問題 😊";

    private final LineProperties props;
    private final GeminiService geminiService;
    private final ServiceItemService serviceItemService;
    private final LineBotAnswers answers;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    private final RestClient restClient = RestClient.create();
    // Gemini 回覆要幾秒，用虛擬執行緒處理，Webhook 先回 200 避免 LINE 判定逾時重送
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    @Override
    public boolean verifySignature(byte[] body, String signature) {
        String secret = props.getBot().getChannelSecret();
        if (!StringUtils.hasText(secret) || !StringUtils.hasText(signature)) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = Base64.getEncoder().encode(mac.doFinal(body));
            return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void handleEventsAsync(byte[] body) {
        JsonNode events;
        try {
            events = objectMapper.readTree(body).path("events");
        } catch (Exception e) {
            log.warn("LINE Webhook 內容無法解析");
            return;
        }
        for (JsonNode event : events) {
            executor.submit(() -> {
                try {
                    handleEvent(event);
                } catch (Exception e) {
                    log.error("處理 LINE 事件失敗", e);
                }
            });
        }
    }

    void handleEvent(JsonNode event) {
        String replyToken = event.path("replyToken").asText(null);
        if (!StringUtils.hasText(replyToken)) {
            return;
        }
        // 重送的事件（LINE 判定前一次逾時）可能已回覆過，replyToken 也多半失效，直接略過
        if (event.path("deliveryContext").path("isRedelivery").asBoolean(false)) {
            return;
        }

        switch (event.path("type").asText()) {
            case "follow" -> reply(replyToken, "感謝加入洗享快官方帳號！🚗✨\n"
                    + "有任何洗車服務、價格、營業時間的問題都可以直接問我，也可以點下方按鈕。\n"
                    + "線上預約請到：" + answers.bookingUrl());
            case "message" -> {
                JsonNode message = event.path("message");
                if (!"text".equals(message.path("type").asText())) {
                    reply(replyToken, NON_TEXT_REPLY);
                    return;
                }
                String text = message.path("text").asText("");
                // 常見話題直接回固定答案，不用 Gemini 額度，也不寫進對話紀錄
                Optional<LineBotTopic> topic = LineBotTopic.match(text);
                if (topic.isPresent()) {
                    reply(replyToken, answers.answer(topic.get()));
                    return;
                }
                String userId = event.path("source").path("userId").asText(null);
                boolean oneOnOne = "user".equals(event.path("source").path("type").asText());
                if (oneOnOne && userId != null) {
                    showLoading(userId);
                }
                reply(replyToken, askGemini(userId, text));
            }
            default -> {
                // 其他事件（unfollow、postback…）目前不處理
            }
        }
    }

    // ------------------------------------------------------------------ Gemini

    private String askGemini(String userId, String text) {
        String userText = text.length() > USER_TEXT_LIMIT ? text.substring(0, USER_TEXT_LIMIT) : text;
        List<ChatTurn> history = loadHistory(userId);
        history.add(new ChatTurn("user", userText));
        try {
            String answer = geminiService.generate(buildSystemPrompt(), history);
            if (answer.length() > LINE_TEXT_LIMIT) {
                answer = answer.substring(0, LINE_TEXT_LIMIT);
            }
            saveHistory(userId, new ChatTurn("user", userText), new ChatTurn("model", answer));
            return answer;
        } catch (Exception e) {
            return FALLBACK_REPLY;
        }
    }

    /** 每次都用最新的服務項目組系統提示，後台改價或上下架後機器人會跟著更新 */
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("你是「洗享快」洗車店 LINE 官方帳號的客服小幫手。\n")
                .append("規則：\n")
                .append("1. 一律使用繁體中文，語氣親切，回答精簡（300 字以內），使用純文字，不要用 Markdown 語法。\n")
                .append("2. 價格、時長、營業時間只能依照下方資料回答，資料沒有的不要自己編造，請客人來電或到官網詢問。\n")
                .append("3. 你無法查詢或修改客人的預約、付款與優惠券；要預約、改期或取消，請客人到官網操作：")
                .append(answers.bookingUrl()).append('\n')
                .append("4. 與洗車、汽車保養無關的問題，簡短禮貌地帶回本店服務。\n\n");

        sb.append("營業時段（實際以官網可預約時段為準）：\n");
        for (ShiftPeriod p : ShiftPeriod.values()) {
            sb.append("- ").append(p.start()).append("～").append(p.end())
                    .append(p.defaultOpen() ? "（通常營業）" : "（不定期開放）").append('\n');
        }

        sb.append("\n目前提供的服務項目：\n");
        try {
            for (ServiceItem s : serviceItemService.listActive(com.carwash.entity.Branch.DEFAULT_ID)) {
                sb.append("- ").append(s.getName())
                        .append(Integer.valueOf(1).equals(s.getBundle()) ? "（組合優惠）" : "")
                        .append("：NT$").append(s.getPrice().stripTrailingZeros().toPlainString())
                        .append("，約 ").append(s.getDurationMinutes()).append(" 分鐘");
                if (StringUtils.hasText(s.getDescription())) {
                    sb.append("，").append(s.getDescription());
                }
                sb.append('\n');
            }
        } catch (Exception e) {
            log.warn("讀取服務項目失敗，系統提示不含服務清單：{}", e.getMessage());
            sb.append("（暫時無法取得，請客人到官網查看）\n");
        }
        return sb.toString();
    }

    private List<ChatTurn> loadHistory(String userId) {
        List<ChatTurn> turns = new ArrayList<>();
        if (userId == null) {
            return turns;
        }
        List<String> raw = stringRedisTemplate.opsForList().range(RedisKeyConstants.lineChatHistoryKey(userId), 0, -1);
        if (raw == null) {
            return turns;
        }
        for (String json : raw) {
            try {
                JsonNode node = objectMapper.readTree(json);
                turns.add(new ChatTurn(node.path("role").asText(), node.path("text").asText()));
            } catch (Exception ignored) {
                // 壞掉的紀錄直接略過
            }
        }
        return turns;
    }

    private void saveHistory(String userId, ChatTurn... newTurns) {
        if (userId == null) {
            return;
        }
        String key = RedisKeyConstants.lineChatHistoryKey(userId);
        try {
            for (ChatTurn turn : newTurns) {
                ObjectNode node = objectMapper.createObjectNode();
                node.put("role", turn.role());
                node.put("text", turn.text());
                stringRedisTemplate.opsForList().rightPush(key, objectMapper.writeValueAsString(node));
            }
            stringRedisTemplate.opsForList().trim(key, -RedisKeyConstants.LINE_CHAT_HISTORY_MAX, -1);
            stringRedisTemplate.expire(key, Duration.ofSeconds(RedisKeyConstants.LINE_CHAT_HISTORY_TTL_SECONDS));
        } catch (Exception e) {
            log.warn("儲存 LINE 對話紀錄失敗：{}", e.getMessage());
        }
    }

    // ------------------------------------------------------------------ LINE Messaging API

    private void reply(String replyToken, String text) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("replyToken", replyToken);
        ObjectNode msg = body.putArray("messages").addObject();
        msg.put("type", "text");
        msg.put("text", text);
        addTopicButtons(msg);
        postToLine(REPLY_URL, body);
    }

    /** 每則回覆下方的話題按鈕（Quick Reply）。LINE 限制最多 13 個、標籤最多 20 字；只有手機版 LINE 會顯示 */
    private static void addTopicButtons(ObjectNode msg) {
        ArrayNode items = msg.putObject("quickReply").putArray("items");
        for (LineBotTopic topic : LineBotTopic.values()) {
            ObjectNode item = items.addObject();
            item.put("type", "action");
            ObjectNode action = item.putObject("action");
            action.put("type", "message");
            action.put("label", topic.label());
            action.put("text", topic.label());
        }
    }

    /** 顯示「輸入中」動畫，等 Gemini 回覆時使用者比較不會以為沒反應（只支援一對一聊天） */
    private void showLoading(String userId) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("chatId", userId);
        body.put("loadingSeconds", 20);
        postToLine(LOADING_URL, body);
    }

    /** 測試會覆寫，避免連到真正的 LINE */
    void postToLine(String url, ObjectNode body) {
        String token = props.getBot().getChannelAccessToken();
        if (!StringUtils.hasText(token)) {
            log.warn("尚未設定 LINE_CHANNEL_ACCESS_TOKEN，無法呼叫 {}", url);
            return;
        }
        try {
            restClient.post()
                    .uri(url)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("呼叫 LINE API 失敗 url={} : {}", url, e.getMessage());
        }
    }
}
