package com.carwash.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class LineBotTopicTest {

    @ParameterizedTest
    @EnumSource(LineBotTopic.class)
    void buttonTextAlwaysHitsItsOwnTopic(LineBotTopic topic) {
        assertThat(LineBotTopic.match(topic.label())).contains(topic);
    }

    @ParameterizedTest
    @CsvSource({
            "請問洗車多少錢？, SERVICES", "有哪些服務, SERVICES", "價目表, SERVICES",
            "請問營業時間是幾點呢, HOURS", "你們開到幾點？, HOURS",
            "我要預約, BOOKING", "你好，請問怎麼預約？, BOOKING", "怎麽預約, BOOKING",
            "可以取消預約嗎, CANCEL", "我想改期～, CANCEL",
            "可以刷卡嗎？, PAYMENT", "可以用 LINE Pay 嗎, PAYMENT", "可以用ＬＩＮＥ　ＰＡＹ嗎, PAYMENT",
            "優惠券要怎麼用？謝謝, COUPON",
            "請問地址在哪裡, BRANCHES", "有哪些分店, BRANCHES",
            "你好, MENU", "哈囉！😊, MENU", "Hello, MENU", "功能, MENU"
    })
    void shortClearQuestionsHit(String text, LineBotTopic expected) {
        assertThat(LineBotTopic.match(text)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "請問休旅車做精緻洗車加打蠟要多少錢，大概要多久？",
            "營業時間和價格", "營業時間？多少錢？",
            "過年期間的營業時間是幾點", "明天下午三點可以預約嗎", "信義店可以刷卡嗎",
            "我昨天預約了但是想取消，已經刷卡的錢會退嗎", "不能取消嗎", "優惠券過期了還能用嗎",
            "你好，我的車有刮痕可以處理嗎", "下雨天適合洗車嗎", "怎麼預約跟取消",
            "謝謝", "請問", "👍", ""
    })
    void otherSentencesGoToGemini(String text) {
        assertThat(LineBotTopic.match(text)).isEmpty();
    }

    @Test
    void noPhraseBelongsToTwoTopics() {
        // 同一句話出現在兩個話題時，只會命中排在前面的，容易漏看
        for (LineBotTopic topic : LineBotTopic.values()) {
            for (String phrase : topic.phrases()) {
                assertThat(LineBotTopic.match(phrase)).as(phrase).contains(topic);
            }
        }
        assertThat(LineBotTopic.match(null)).isEmpty();
    }
}
