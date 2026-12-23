package com.carwash.service;

import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.repository.PaymentRepository;
import com.carwash.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 定時取消「線上付款預約建立超過 2 小時仍未完成付款」的預約。
 * 取消前一定先向金流查詢：只有金流明確表示沒付款才取消；查詢失敗或結果不明就保留，稍後再查。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UnpaidReservationScheduler {

    private static final long PAYMENT_TIMEOUT_HOURS = 2;
    /** 剛開的付款頁還可能付款成功：藍新付款頁 15 分鐘失效（見 NewebPayServiceImpl 的 TradeLimit），再留 5 分鐘緩衝 */
    private static final Duration PAYMENT_PAGE_GRACE = Duration.ofMinutes(20);
    /** 查詢失敗後隔多久再查；藍新查詢失敗太多次會鎖住查詢功能 4 小時（TRA10071），不能每分鐘重試 */
    private static final Duration RETRY_AFTER = Duration.ofMinutes(10);
    /** 單次執行上限；要在 ShedLock 的 5 分鐘內結束，剩下的下一輪再處理 */
    private static final Duration MAX_RUN = Duration.ofMinutes(2);

    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final ReservationService reservationService;
    private final NewebPayService newebPayService;
    private final LinePayService linePayService;

    private final Map<Long, LocalDateTime> retryAt = new ConcurrentHashMap<>();

    @Scheduled(fixedDelay = 60_000)
    @SchedulerLock(name = "cancelUnpaidCreditCardReservations", lockAtMostFor = "PT5M", lockAtLeastFor = "PT20S")
    public void cancelUnpaidCreditCardReservations() {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> overdue = reservationRepository.findUnpaidCreditCardBefore(now.minusHours(PAYMENT_TIMEOUT_HOURS));
        retryAt.keySet().retainAll(overdue.stream().map(Reservation::getId).collect(Collectors.toSet()));
        for (Reservation r : overdue) {
            if (LocalDateTime.now().isAfter(now.plus(MAX_RUN))) {
                return;
            }
            if (now.isBefore(retryAt.getOrDefault(r.getId(), now))) {
                continue;
            }
            try {
                cancelIfUnpaid(r.getId(), now);
            } catch (Exception e) {
                retryAt.put(r.getId(), now.plus(RETRY_AFTER));
                log.warn("預約 {} 逾時，但無法確認是否已付款，先不取消：{}", r.getId(), e.getMessage());
            }
        }
    }

    private void cancelIfUnpaid(Long reservationId, LocalDateTime now) {
        List<Payment> pending = paymentRepository.findByReservationId(reservationId).stream()
                .filter(p -> p.getPaymentStatus() == PaymentStatus.UNPAID && p.getProvider() != null)
                .toList();
        if (pending.stream().anyMatch(p -> p.getCreatedAt().isAfter(now.minus(PAYMENT_PAGE_GRACE)))) {
            return; // 會員剛重新開啟付款頁，等它失效
        }
        for (Payment p : pending) {
            boolean unpaid = PaymentProviders.LINE_PAY.equals(p.getProvider())
                    ? linePayService.confirmUnpaid(p.getId())
                    : newebPayService.confirmUnpaid(p.getId());
            if (!unpaid) {
                retryAt.put(reservationId, now.plus(RETRY_AFTER));
                log.warn("預約 {} 逾時，但付款單 {} 已付款或結果不明，不取消", reservationId, p.getId());
                return;
            }
        }
        if (reservationService.cancelIfStillUnpaid(reservationId)) {
            log.info("預約 {} 線上付款逾時未付款，已自動取消", reservationId);
        }
    }
}
