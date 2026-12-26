package com.carwash.service;

import com.carwash.config.LineProperties;
import com.carwash.constant.BusinessHours;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.constant.ShiftPeriod;
import com.carwash.entity.Branch;
import com.carwash.entity.ServiceItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** LINE 機器人各話題的固定回覆。時數、時段、價格都從現有規則與資料帶出，不在文字裡另外寫死 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LineBotAnswers {

    /** LINE 單則文字訊息上限 5000 字，留一點空間給結尾 */
    private static final int LIST_LIMIT = 4500;
    private static final String NO_SERVICE = "目前沒有上架的服務";

    private final LineProperties props;
    private final ServiceItemService serviceItemService;
    private final BranchService branchService;

    @Value("${app.base-url:http://localhost:5300/carwash}")
    private String appBaseUrl;

    public String answer(LineBotTopic topic) {
        return switch (topic) {
            case SERVICES -> services();
            case HOURS -> hours();
            case BOOKING -> booking();
            case CANCEL -> cancel();
            case PAYMENT -> payment();
            case COUPON -> coupon();
            case BRANCHES -> branches();
            case MENU -> menu();
        };
    }

    public String bookingUrl() {
        return siteUrl("/reservations/create");
    }

    /** 有設定 LIFF 就給 LIFF 網址，在 LINE 裡點開會直接以 LINE 身分登入；否則給一般網址 */
    private String siteUrl(String path) {
        String liffId = props.getLogin().getLiffId();
        return StringUtils.hasText(liffId) ? "https://liff.line.me/" + liffId + path : appBaseUrl + path;
    }

    private String services() {
        try {
            // 內容相同的分店併成一段，分店多的時候不會洗版
            Map<String, List<String>> branchesByList = new LinkedHashMap<>();
            for (Branch b : branchService.listActive()) {
                String list = serviceItemService.listActive(b.getId()).stream()
                        .map(LineBotAnswers::serviceLine).collect(Collectors.joining("\n"));
                branchesByList.computeIfAbsent(list.isEmpty() ? NO_SERVICE : list, k -> new ArrayList<>()).add(b.getName());
            }
            if (branchesByList.keySet().stream().anyMatch(list -> !list.equals(NO_SERVICE))) {
                // 各店內容都一樣（或只有一間店）就不用標分店
                String body = branchesByList.size() == 1
                        ? branchesByList.keySet().iterator().next()
                        : branchesByList.entrySet().stream()
                                .map(e -> "【" + String.join("、", e.getValue()) + "】\n" + e.getKey())
                                .collect(Collectors.joining("\n\n"));
                return "目前提供的服務與價格 🚗\n\n" + cut(body) + "\n\n看詳細介紹：" + siteUrl("/services");
            }
        } catch (Exception e) {
            log.warn("LINE 機器人讀取服務項目失敗：{}", e.getMessage());
        }
        return "目前暫時查不到服務項目，請到官網查看：" + siteUrl("/services");
    }

    private static String serviceLine(ServiceItem s) {
        return "・" + s.getName() + (Integer.valueOf(1).equals(s.getBundle()) ? "（組合優惠）" : "")
                + "　NT$" + new DecimalFormat("#,##0.##").format(s.getPrice())
                + "，約 " + s.getDurationMinutes() + " 分鐘";
    }

    private static String cut(String body) {
        return body.length() <= LIST_LIMIT ? body
                : body.substring(0, body.lastIndexOf('\n', LIST_LIMIT)) + "\n…其餘請到官網查看";
    }

    private String hours() {
        String usual = periods(true);
        String extra = periods(false);
        return "我們的營業時間 🕗\n\n"
                + "通常營業：" + usual + "\n"
                + (extra.isEmpty() ? "" : "不定期開放：" + extra + "\n")
                + "\n遇到休息日或臨時調整會不一樣，請以官網可預約的時段為準：" + bookingUrl();
    }

    private static String periods(boolean defaultOpen) {
        return Arrays.stream(ShiftPeriod.values()).filter(p -> p.defaultOpen() == defaultOpen)
                .map(p -> p.start() + "～" + p.end()).collect(Collectors.joining("、"));
    }

    private String booking() {
        return "線上預約很簡單 😊\n\n"
                + "1. 打開預約頁並登入會員\n"
                + "2. 選擇車輛、服務和時段\n"
                + "3. 確認內容後送出，再選付款方式\n\n"
                + "請預約 " + BusinessHours.MIN_LEAD_HOURS + " 小時以後的時段。\n"
                + "立即預約：" + bookingUrl();
    }

    private String cancel() {
        return "取消預約：預約開始 " + SelfCancelPolicy.HOURS + " 小時前，可以到官網「我的預約」自行取消；"
                + "不到 " + SelfCancelPolicy.HOURS + " 小時就要請店家協助。\n\n"
                + "想改期：目前不能直接改時間，請先取消原本的預約，再重新預約新的時段"
                + "（新時段要在 " + BusinessHours.MIN_LEAD_HOURS + " 小時以後）。建議先確認想要的時段還有空位再取消喔。\n\n"
                // 客人取消、店家取消、逾時未付款都不會退券；日後若改成會退，這段要一起改
                + "提醒您：預約時用掉的優惠券，取消後不會退回，改期重新預約時也不能再用同一張。"
                + "不論是您自己取消、店家取消，或逾時未付款自動取消，都是一樣的。\n\n"
                + "我的預約：" + siteUrl("/reservations");
    }

    private String payment() {
        return "預約時可以選擇這些付款方式 💳\n\n"
                + "・信用卡（線上刷卡）\n"
                + "・LINE Pay\n"
                + "・現場付現\n\n"
                + "線上付款成功後，預約會自動確認；選現場付現的話，要等店家確認。\n"
                + "選了線上付款但 " + UnpaidReservationScheduler.PAYMENT_TIMEOUT_HOURS + " 小時內沒有完成，預約會自動取消喔。";
    }

    private String coupon() {
        return "優惠券有兩種用法 🎟️\n\n"
                + "1. 線上預約：在預約的最後一步選擇優惠券，會直接折抵。\n"
                + "2. 到店使用：到「我的優惠券」點使用，把畫面給店員看。"
                + "開始出示後 " + CouponService.REDEEM_MINUTES + " 分鐘就會算已使用，不能復原，請等店員在面前再按。\n\n"
                + "每張券的最低消費和有效期限不同，請以券上寫的為準。\n"
                + "我的優惠券：" + siteUrl("/coupons");
    }

    private String branches() {
        try {
            List<Branch> active = branchService.listActive();
            if (!active.isEmpty()) {
                return "目前營業的分店 📍\n\n"
                        + active.stream().map(LineBotAnswers::branchBlock).collect(Collectors.joining("\n\n"))
                        + "\n\n線上預約：" + bookingUrl();
            }
        } catch (Exception e) {
            log.warn("LINE 機器人讀取分店失敗：{}", e.getMessage());
        }
        return "目前暫時查不到分店資訊，請到官網查看：" + bookingUrl();
    }

    /** 地址、電話沒填就不顯示 */
    private static String branchBlock(Branch b) {
        return "【" + b.getName() + "】"
                + (StringUtils.hasText(b.getAddress()) ? "\n地址：" + b.getAddress().trim() : "")
                + (StringUtils.hasText(b.getPhone()) ? "\n電話：" + b.getPhone().trim() : "");
    }

    private String menu() {
        return "您好，我是洗享快小幫手 🚗✨\n可以點下方按鈕，或直接輸入想問的話題：\n\n"
                + Arrays.stream(LineBotTopic.values()).filter(t -> t != LineBotTopic.MENU)
                        .map(t -> "・" + t.label()).collect(Collectors.joining("\n"))
                + "\n\n其他洗車問題也可以直接問我 😊";
    }
}
