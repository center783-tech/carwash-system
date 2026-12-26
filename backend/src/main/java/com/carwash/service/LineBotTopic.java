package com.carwash.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * LINE 機器人由程式直接回固定答案的話題（不呼叫 Gemini）。
 * 比對採「整句相符」：只去掉標點、空白、表情符號和「請問」「嗎」這類客套字，剩下的字要和清單一模一樣才算命中，
 * 帶有其他條件或一次問多件事的句子都不會命中，照舊交給 Gemini。
 */
public enum LineBotTopic {

    SERVICES("服務與價格",
            "服務", "服務項目", "服務內容", "價格", "價錢", "價目表", "價位", "費用", "收費", "多少錢", "怎麼收費", "如何收費",
            "洗車多少錢", "洗車價格", "洗車費用", "洗車怎麼收費", "服務價格", "服務項目價格", "有什麼服務", "有哪些服務", "有哪些服務項目",
            "你們有什麼服務", "你們有哪些服務"),
    HOURS("營業時間",
            "營業時段", "營業時間是幾點", "營業時間幾點", "營業時間到幾點", "幾點開門", "幾點開始營業", "幾點營業", "幾點關門", "幾點打烊",
            "營業到幾點", "開到幾點", "你們幾點開門", "你們幾點關門", "你們營業到幾點", "你們開到幾點", "你們的營業時間", "什麼時候營業"),
    BOOKING("怎麼預約",
            "預約", "我要預約", "我想預約", "想預約", "如何預約", "怎樣預約", "預約洗車", "我要預約洗車", "我想預約洗車", "怎麼預約洗車",
            "線上預約", "預約方式", "預約流程", "預約網址", "預約連結", "要怎麼預約", "可以預約", "哪裡預約", "在哪裡預約"),
    CANCEL("取消與改期",
            "取消", "改期", "取消預約", "我要取消", "我想取消", "我要取消預約", "我想取消預約", "怎麼取消", "怎麼取消預約", "如何取消",
            "如何取消預約", "要怎麼取消", "要怎麼取消預約", "可以取消", "可以取消預約", "我要改期", "我想改期", "怎麼改期", "如何改期",
            "可以改期", "預約改期", "改時間", "我要改時間", "我想改時間", "可以改時間", "更改預約", "修改預約", "更改預約時間",
            "修改預約時間", "改預約時間", "怎麼改時間", "怎麼改預約時間", "取消或改期"),
    PAYMENT("付款方式",
            "付款", "怎麼付款", "如何付款", "要怎麼付款", "怎麼付錢", "支付方式", "有哪些付款方式", "有什麼付款方式", "可以刷卡", "能刷卡",
            "可以刷信用卡", "可以用信用卡", "可以linepay", "可以用linepay", "能用linepay", "可以付現", "可以付現金", "可以現場付款",
            "可以現場付現", "收現金"),
    COUPON("優惠券怎麼用",
            "優惠券", "優惠卷", "折價券", "優惠券使用", "優惠券使用方式", "優惠券使用方法", "怎麼用優惠券", "怎麼使用優惠券", "如何使用優惠券",
            "優惠券如何使用", "優惠券怎麼使用", "優惠券要怎麼用", "優惠券在哪裡", "優惠券在哪"),
    BRANCHES("分店資訊",
            "分店", "地址", "電話", "店址", "地點", "分店地址", "分店電話", "有哪些分店", "有幾間分店", "有什麼分店", "你們有哪些分店",
            "你們在哪", "你們在哪裡", "店在哪", "店在哪裡", "在哪裡", "地址在哪", "地址在哪裡", "聯絡電話", "聯絡方式", "電話多少",
            "電話幾號", "地址電話"),
    MENU("選單",
            "你好", "您好", "哈囉", "哈嘍", "嗨", "嗨嗨", "hi", "hello", "hey", "安安", "早安", "午安", "晚安", "你好嗎",
            "功能", "功能表", "功能選單", "主選單", "menu", "help", "幫助", "說明", "可以問什麼", "你會什麼", "有什麼功能");

    /** 開頭的招呼與客套，去掉後再比一次；長的排前面 */
    private static final List<String> OPENERS = List.of("我想請問一下", "想請問一下", "我想請問", "想請問", "請問一下", "請問", "我想問", "想問",
            "你好", "您好", "哈囉", "嗨", "hello", "hi");
    /** 結尾的語助詞與道謝 */
    private static final List<String> CLOSERS = List.of("謝謝你", "謝謝您", "謝謝", "感謝", "嗎", "呢", "啊", "呀", "喔", "哦", "耶", "吧");

    private final String label;
    private final Set<String> phrases;

    LineBotTopic(String label, String... phrases) {
        this.label = label;
        this.phrases = Set.copyOf(Arrays.asList(phrases));
    }

    /** 按鈕上的字，也是點下去會送出的文字 */
    public String label() {
        return label;
    }

    Set<String> phrases() {
        return phrases;
    }

    /** 找出這句話明確在問的話題；沒把握就回傳空，交給 Gemini */
    public static Optional<LineBotTopic> match(String text) {
        if (text == null) {
            return Optional.empty();
        }
        // NFKC：全形英數轉半形；接著只留文字與數字
        String plain = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .replace('麽', '麼');
        return find(plain).or(() -> find(stripCourtesy(plain)));
    }

    private static Optional<LineBotTopic> find(String plain) {
        return Arrays.stream(values())
                .filter(t -> t.label.equals(plain) || t.phrases.contains(plain))
                .findFirst();
    }

    private static String stripCourtesy(String plain) {
        String s = plain;
        for (boolean changed = true; changed; ) {
            String before = s;
            for (String opener : OPENERS) {
                if (s.startsWith(opener)) {
                    s = s.substring(opener.length());
                    break;
                }
            }
            for (String closer : CLOSERS) {
                if (s.endsWith(closer)) {
                    s = s.substring(0, s.length() - closer.length());
                    break;
                }
            }
            changed = !s.equals(before);
        }
        return s;
    }
}
