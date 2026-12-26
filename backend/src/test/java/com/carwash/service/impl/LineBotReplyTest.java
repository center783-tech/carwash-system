package com.carwash.service.impl;

import com.carwash.config.LineProperties;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.entity.Branch;
import com.carwash.entity.ServiceItem;
import com.carwash.service.BranchService;
import com.carwash.service.GeminiService;
import com.carwash.service.LineBotAnswers;
import com.carwash.service.LineBotTopic;
import com.carwash.service.ServiceItemService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 機器人實際回給客人的內容；不連 LINE、Gemini、Redis */
class LineBotReplyTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final LineProperties props = new LineProperties();
    private final GeminiService gemini = mock(GeminiService.class);
    private final ServiceItemService services = mock(ServiceItemService.class);
    private final BranchService branches = mock(BranchService.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ListOperations<String, String> history = mock(ListOperations.class);
    /** 送往 LINE 的內容，依序記下回覆的 body */
    private final List<ObjectNode> replies = new ArrayList<>();
    private int loadingCalls;
    private LineBotServiceImpl bot;

    @BeforeEach
    void setUp() {
        LineBotAnswers answers = new LineBotAnswers(props, services, branches);
        ReflectionTestUtils.setField(answers, "appBaseUrl", "https://example.test/carwash");
        bot = new LineBotServiceImpl(props, gemini, services, answers, redis, mapper) {
            @Override
            void postToLine(String url, ObjectNode body) {
                if (url.endsWith("/reply")) replies.add(body);
                else loadingCalls++;
            }
        };
        when(redis.opsForList()).thenReturn(history);
        when(branches.listActive()).thenReturn(List.of(branch(1, "總店", null, null)));
        when(services.listActive(1L)).thenReturn(List.of(
                item("精緻洗車", 800, 60, 0), item("洗車＋打蠟", 1500, 150, 1)));
    }

    @AfterEach
    void tearDown() {
        bot.shutdown();
    }

    @ParameterizedTest
    @EnumSource(LineBotTopic.class)
    void fixedTopicsNeverTouchGeminiOrHistory(LineBotTopic topic) throws Exception {
        String text = say(topic.label());

        assertThat(text).isNotBlank().doesNotContain("null", "**", "＊＊");
        assertThat(loadingCalls).isZero();
        verifyNoInteractions(gemini, redis);
        assertButtons();
    }

    @Test
    void servicesShowLivePrices() throws Exception {
        assertThat(say("價格"))
                .contains("・精緻洗車　NT$800，約 60 分鐘", "・洗車＋打蠟（組合優惠）　NT$1,500，約 150 分鐘")
                .doesNotContain("【");
    }

    @Test
    void servicesListEveryBranchAndMergeIdenticalOnes() throws Exception {
        when(branches.listActive()).thenReturn(List.of(branch(1, "總店", null, null),
                branch(2, "信義店", null, null), branch(3, "板橋店", null, null), branch(4, "新店店", null, null)));
        when(services.listActive(2L)).thenReturn(List.of(item("精緻洗車", 900, 60, 0)));
        List<ServiceItem> sameAsMain = List.of(item("精緻洗車", 800, 60, 0), item("洗車＋打蠟", 1500, 150, 1));
        when(services.listActive(3L)).thenReturn(sameAsMain);
        when(services.listActive(4L)).thenReturn(List.of());

        assertThat(say("服務與價格")).contains("【總店、板橋店】\n・精緻洗車　NT$800",
                "【信義店】\n・精緻洗車　NT$900", "【新店店】\n目前沒有上架的服務");
    }

    @Test
    void servicesStayWithinLineLimitAndSurviveReadFailure() throws Exception {
        when(services.listActive(1L)).thenReturn(IntStream.range(0, 400)
                .mapToObj(i -> item("服務項目" + i, 1000, 60, 0)).toList());
        assertThat(say("價格")).hasSizeLessThanOrEqualTo(5000).contains("其餘請到官網查看", "/services");

        when(services.listActive(1L)).thenReturn(List.of());
        assertThat(say("價格")).contains("暫時查不到", "/services");

        when(services.listActive(1L)).thenThrow(new IllegalStateException("db"));
        assertThat(say("價格")).contains("暫時查不到", "/services");
    }

    @Test
    void branchesHideEmptyAddressAndPhone() throws Exception {
        when(branches.listActive()).thenReturn(List.of(branch(1, "總店", null, " "),
                branch(2, "信義店", "測試市測試路 1 號", "02-0000-0000")));

        assertThat(say("分店資訊")).contains("【總店】\n\n【信義店】\n地址：測試市測試路 1 號\n電話：02-0000-0000");
    }

    @Test
    void repliesFollowExistingRules() throws Exception {
        assertThat(say("營業時間")).contains("通常營業：08:00～12:00、13:00～17:00", "不定期開放：19:00～22:00", "官網可預約的時段為準");
        assertThat(say("取消預約")).contains("預約開始 " + SelfCancelPolicy.HOURS + " 小時前",
                "優惠券，取消後不會退回", "改期重新預約時也不能再用同一張");
        assertThat(say("付款方式")).contains("信用卡", "LINE Pay", "現場付現").doesNotContain("ATM", "藍新");
        assertThat(say("怎麼預約")).contains("https://example.test/carwash/reservations/create");
        props.getLogin().setLiffId("test-liff");
        assertThat(say("怎麼預約")).contains("https://liff.line.me/test-liff/reservations/create");
    }

    @Test
    void otherQuestionsStillUseGeminiAndSaveHistory() throws Exception {
        when(gemini.generate(anyString(), any())).thenReturn("休旅車也可以洗喔");

        assertThat(say("我的休旅車有點大，請問可以洗嗎？大概要多久")).isEqualTo("休旅車也可以洗喔");
        assertThat(loadingCalls).isEqualTo(1);
        verify(history, org.mockito.Mockito.times(2)).rightPush(anyString(), anyString());
        assertButtons();
    }

    @Test
    void geminiFailureStillOffersButtons() throws Exception {
        when(gemini.generate(anyString(), any())).thenThrow(new IllegalStateException("quota"));

        assertThat(say("我的休旅車有點大，請問可以洗嗎？")).startsWith("抱歉").contains("下方按鈕");
        verify(history, never()).rightPush(anyString(), anyString());
        assertButtons();
    }

    @Test
    void welcomeAndNonTextRepliesHaveButtons() throws Exception {
        send("{\"type\":\"follow\",\"replyToken\":\"r\"}");
        assertThat(lastText()).contains("感謝加入");
        assertButtons();

        send("{\"type\":\"message\",\"replyToken\":\"r\",\"message\":{\"type\":\"sticker\"}}");
        assertThat(lastText()).contains("只看得懂文字");
        assertButtons();
    }

    /** LINE 官方限制：最多 13 個、標籤最多 20 字、送出文字最多 300 字 */
    private void assertButtons() {
        JsonNode items = replies.getLast().path("messages").path(0).path("quickReply").path("items");
        assertThat(items.size()).isEqualTo(LineBotTopic.values().length).isBetween(1, 13);
        for (JsonNode item : items) {
            assertThat(item.path("type").asText()).isEqualTo("action");
            JsonNode action = item.path("action");
            assertThat(action.path("type").asText()).isEqualTo("message");
            assertThat(action.path("label").asText()).isNotBlank().hasSizeLessThanOrEqualTo(20);
            assertThat(LineBotTopic.match(action.path("text").asText())).isPresent();
        }
    }

    private String say(String text) throws Exception {
        ObjectNode event = mapper.createObjectNode();
        event.put("type", "message").put("replyToken", "r");
        event.putObject("source").put("type", "user").put("userId", "U1");
        event.putObject("message").put("type", "text").put("text", text);
        bot.handleEvent(event);
        return lastText();
    }

    private void send(String json) throws Exception {
        bot.handleEvent(mapper.readTree(json));
    }

    private String lastText() {
        return replies.getLast().path("messages").path(0).path("text").asText();
    }

    private static Branch branch(long id, String name, String address, String phone) {
        return Branch.builder().id(id).code("b" + id).name(name).address(address).phone(phone).build();
    }

    private static ServiceItem item(String name, int price, int minutes, int bundle) {
        return ServiceItem.builder().name(name).price(new BigDecimal(price + ".00")).durationMinutes(minutes)
                .bundle(bundle).status(1).build();
    }
}
