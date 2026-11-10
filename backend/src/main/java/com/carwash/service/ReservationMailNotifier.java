package com.carwash.service;

import com.carwash.entity.Member;
import com.carwash.entity.Reservation;
import com.carwash.entity.ServiceItem;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * 預約的 Email 通知：預約建立成功、店家確認預約時寄給會員。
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

    // 單一執行緒依序寄出，「預約成功」一定比「預約已確認」先到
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

    /** 會員建立預約成功（待確認）。 */
    public void reservationCreated(Reservation reservation) {
        send(reservation, "【洗車預約系統】預約成功通知",
                "您的洗車預約已建立成功，以下是預約內容：",
                "目前狀態：待確認。店家確認後會再寄信通知您。");
    }

    /** 預約從待確認變成已確認（店家按確認，或付款完成）。 */
    public void reservationConfirmed(Reservation reservation) {
        send(reservation, "【洗車預約系統】預約已確認",
                "店家已確認您的洗車預約，以下是預約內容：",
                "目前狀態：已確認。請於預約時間準時到店，如需取消請提前登入網站操作。");
    }

    private void send(Reservation reservation, String subject, String intro, String statusLine) {
        Member member = reservation.getMember();
        if (member == null || member.getEmail() == null || member.getEmail().isBlank()) {
            return;
        }
        String to = member.getEmail();
        String body;
        try {
            body = buildBody(reservation, member, intro, statusLine);
        } catch (RuntimeException e) {
            log.warn("預約通知信內容產生失敗 reservationId={}：{}", reservation.getId(), e.getMessage());
            return;
        }
        Runnable task = () -> {
            try {
                mailService.sendEmail(to, subject, body);
            } catch (RuntimeException e) {
                // MailService 已記錄詳細錯誤
                log.warn("預約通知信寄送失敗 reservationId={}", reservation.getId());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(task);
                }
            });
        } else {
            executor.execute(task);
        }
    }

    private String buildBody(Reservation r, Member member, String intro, String statusLine) {
        String name = member.getRealName() != null && !member.getRealName().isBlank()
                ? member.getRealName() : member.getUsername();
        List<ServiceItem> services = r.getServices() != null && !r.getServices().isEmpty()
                ? r.getServices()
                : (r.getServiceItem() != null ? List.of(r.getServiceItem()) : List.of());
        String serviceNames = services.stream().map(ServiceItem::getName).collect(Collectors.joining("、"));
        String weekday = r.getReservationDate().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.TAIWAN);

        StringBuilder sb = new StringBuilder()
                .append(name).append(" 您好，\n\n")
                .append(intro).append("\n\n")
                .append("預約編號：").append(r.getId()).append("\n")
                .append("預約日期：").append(r.getReservationDate().format(DATE)).append("（").append(weekday).append("）\n")
                .append("預約時段：").append(r.getTimeSlotStart().format(TIME));
        if (r.getTimeSlotEnd() != null) {
            sb.append(" ~ ").append(r.getTimeSlotEnd().format(TIME));
        }
        sb.append("\n");
        if (r.getVehicle() != null) {
            sb.append("車牌號碼：").append(r.getVehicle().getPlateNumber()).append("\n");
        }
        sb.append("服務項目：").append(serviceNames).append("\n");
        if (r.getZone() != null) {
            sb.append("停車區：").append(r.getZone().getName()).append("\n");
        }
        if (r.getTotalAmount() != null) {
            sb.append("金額：NT$").append(r.getTotalAmount().stripTrailingZeros().toPlainString()).append("\n");
        }
        if (r.getRemark() != null && !r.getRemark().isBlank()) {
            sb.append("備註：").append(r.getRemark()).append("\n");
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
