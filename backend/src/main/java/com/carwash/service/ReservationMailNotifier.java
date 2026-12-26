package com.carwash.service;

import com.carwash.constant.CancelReason;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.entity.Member;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.ServiceItem;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * 預約的 Email 通知：預約變成已確認、預約取消、店家在洗車前照片留言時寄給會員。剛建立（待確認）不寄。
 * 信件內容在交易內組好（避免交易結束後讀不到關聯資料），交易成功提交後才在背景寄出；
 * 寄信慢或失敗都不影響預約本身。沒有 Email 的會員（例如 LINE 自動建立）不寄。
 */
@Slf4j
@Component
public class ReservationMailNotifier {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final MailService mailService;
    private final String appBaseUrl;

    // 單一執行緒依序寄出，同一筆預約的「已確認」一定比「已取消」先到
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "reservation-mail");
        t.setDaemon(true);
        return t;
    });

    public ReservationMailNotifier(MailService mailService,
                                   @Value("${app.base-url:http://localhost:5300/carwash}") String appBaseUrl) {
        this.mailService = mailService;
        this.appBaseUrl = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
    }

    /**
     * 預約從待確認變成已確認（店家按確認、收現金，或線上付款成功自動確認）；只在狀態真的改變時呼叫，每筆預約只寄一次。
     * payments 是確認當下的付款單，有已付款的才寫付款金額。
     */
    public void reservationConfirmed(Reservation reservation, List<Payment> payments) {
        BigDecimal paid = sumOf(payments, PaymentStatus.PAID);
        send(reservation, "【洗車預約系統】預約已確認",
                "您的洗車預約已確認，以下是預約內容：",
                "目前狀態：已確認\n" + (paid.signum() > 0 ? "付款狀態：已付款 " + money(paid) + "\n" : "")
                        + "\n請於預約時間準時到店。如需取消，請在預約開始 " + SelfCancelPolicy.HOURS
                        + " 小時前登入網站操作；之後無法自行取消，請聯絡店家。");
    }

    /**
     * 預約已取消（客人、店家或逾時未付款）。payments 是取消處理完之後的付款單，退款文字依實際狀態寫：
     * 已退款才寫已退款；仍是已付款（現金等無法線上退款）就請客人聯絡店家；沒付過款就不提。
     */
    public void reservationCancelled(Reservation reservation, CancelReason reason, List<Payment> payments) {
        if (!hasEmail(reservation.getMember())) {
            log.info("預約已取消，會員沒有 Email，不寄通知信 reservationId={}", reservation.getId());
            return;
        }
        send(reservation, "【洗車預約系統】預約已取消",
                "您的洗車預約已取消，以下是原本的預約內容：",
                "目前狀態：已取消\n取消原因：" + reason.label() + refundLines(payments));
    }

    private static String refundLines(List<Payment> payments) {
        BigDecimal refunded = sumOf(payments, PaymentStatus.REFUNDED);
        BigDecimal kept = sumOf(payments, PaymentStatus.PAID);
        String lines = "";
        if (refunded.signum() > 0) {
            lines += "\n退款狀態：已退款 " + money(refunded) + "，將退回原付款方式，實際入帳時間依發卡銀行或支付業者而定。";
        }
        if (kept.signum() > 0) {
            lines += "\n退款狀態：您已付的 " + money(kept) + " 尚未退款，請聯絡店家處理。";
        }
        return lines;
    }

    private static BigDecimal sumOf(List<Payment> payments, PaymentStatus status) {
        return payments.stream().filter(p -> p.getPaymentStatus() == status)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String money(BigDecimal amount) {
        return "NT$" + amount.stripTrailingZeros().toPlainString();
    }

    /** 信件是純文字（不會被當成 HTML），使用者輸入的內容只要去掉換行與控制字元，就不能偽造信裡的其他欄位 */
    private static String oneLine(String userInput) {
        return userInput == null ? "" : userInput.replaceAll("[\\p{Cntrl}\\u0085\\u2028\\u2029]+", " ").strip();
    }

    /**
     * 店家在洗車前照片留言給會員。orderInfo 為訂單說明（例如「2026/11/20 10:00 的洗車預約」），
     * forReservation 為 true 時附上「我的預約」連結（現場單會員在網站上看不到，只寄留言內容）。
     */
    public void orderMessage(Member member, String orderInfo, String message, boolean forReservation) {
        if (!hasEmail(member)) {
            return;
        }
        StringBuilder sb = new StringBuilder()
                .append(displayName(member)).append(" 您好，\n\n")
                .append("店家在您 ").append(orderInfo).append(" 留言：\n\n")
                .append(message).append("\n\n");
        if (forReservation) {
            sb.append("查看洗車前照片與留言：").append(appBaseUrl).append("/reservations\n\n");
        }
        sb.append("此信件由系統自動寄出，請勿直接回覆。");
        sendAfterCommit(member.getEmail(), "【洗車預約系統】店家留言通知", sb.toString(), "店家留言 " + orderInfo);
    }

    private void send(Reservation reservation, String subject, String intro, String statusLine) {
        Member member = reservation.getMember();
        if (!hasEmail(member)) {
            return;
        }
        String body;
        try {
            body = buildBody(reservation, member, intro, statusLine);
        } catch (RuntimeException e) {
            log.warn("預約通知信內容產生失敗 reservationId={}：{}", reservation.getId(), e.getMessage());
            return;
        }
        sendAfterCommit(member.getEmail(), subject, body, "reservationId=" + reservation.getId());
    }

    private static boolean hasEmail(Member member) {
        return member != null && member.getEmail() != null && !member.getEmail().isBlank();
    }

    private static String displayName(Member member) {
        return member.getRealName() != null && !member.getRealName().isBlank()
                ? member.getRealName() : member.getUsername();
    }

    private void sendAfterCommit(String to, String subject, String body, String logLabel) {
        Runnable task = () -> {
            try {
                mailService.sendEmail(to, subject, body);
            } catch (RuntimeException e) {
                // MailService 已記錄詳細錯誤
                log.warn("通知信寄送失敗 {}", logLabel);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        executor.execute(task);
                    } catch (RuntimeException e) {
                        // 例如系統正在關閉；資料已提交，不能讓呼叫端以為操作失敗
                        log.warn("通知信無法排入寄送 {}：{}", logLabel, e.getMessage());
                    }
                }
            });
        } else {
            executor.execute(task);
        }
    }

    /** 有多間分店時信裡要寫明是哪一間；沒有分店資料（舊資料或測試）就不寫 */
    private static String branchLine(Reservation r) {
        if (r.getBranch() == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder("分店：").append(r.getBranch().getName());
        if (r.getBranch().getAddress() != null && !r.getBranch().getAddress().isBlank()) {
            sb.append("（").append(r.getBranch().getAddress()).append("）");
        }
        return sb.append("\n").toString();
    }

    private String buildBody(Reservation r, Member member, String intro, String statusLine) {
        String name = oneLine(displayName(member));
        List<ServiceItem> services = r.getServices() != null && !r.getServices().isEmpty()
                ? r.getServices()
                : (r.getServiceItem() != null ? List.of(r.getServiceItem()) : List.of());
        String serviceNames = services.stream().map(ServiceItem::getName).collect(Collectors.joining("、"));
        String weekday = r.getReservationDate().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.TAIWAN);

        StringBuilder sb = new StringBuilder()
                .append(name).append(" 您好，\n\n")
                .append(intro).append("\n\n")
                .append("預約編號：").append(r.getId()).append("\n")
                .append(branchLine(r))
                .append("預約日期：").append(r.getReservationDate().format(DATE)).append("（").append(weekday).append("）\n")
                .append("預約時段：").append(r.getTimeSlotStart().format(TIME));
        if (r.getTimeSlotEnd() != null) {
            sb.append(" ~ ").append(r.getTimeSlotEnd().format(TIME));
        }
        sb.append("\n");
        if (r.getVehicle() != null) {
            sb.append("車牌號碼：").append(oneLine(r.getVehicle().getPlateNumber())).append("\n");
        }
        sb.append("服務項目：").append(serviceNames).append("\n");
        if (r.getZone() != null) {
            sb.append("停車區：").append(r.getZone().getName()).append("\n");
        }
        if (r.getTotalAmount() != null) {
            sb.append("金額：").append(money(r.getTotalAmount())).append("\n");
        }
        if (r.getRemark() != null && !r.getRemark().isBlank()) {
            sb.append("備註：").append(oneLine(r.getRemark())).append("\n");
        }
        sb.append("\n").append(statusLine).append("\n\n")
                .append("查看我的預約：").append(appBaseUrl).append("/reservations\n\n")
                .append("此信件由系統自動寄出，請勿直接回覆。");
        return sb.toString();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
