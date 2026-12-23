package com.carwash.service;

import com.carwash.constant.NotifyStatus;
import com.carwash.constant.PaymentStatus;
import com.carwash.entity.Payment;
import com.carwash.entity.PaymentNotification;
import com.carwash.repository.PaymentNotificationRepository;
import com.carwash.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Consumer;

/**
 * 「錢收了但不該收」（重複付款、預約取消後才付款成功）的自動退款。
 * 每次退款在 payment_notifications 留一筆紀錄：REFUND_PENDING → REFUNDED／REFUND_FAILED。
 * 停在 REFUND_PENDING（例如退款途中當機）或 REFUND_FAILED 的，付款單仍是 PAID，需要店家到金流後台確認後人工處理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AutoRefundService {

    private final PaymentRepository paymentRepository;
    private final PaymentNotificationRepository notificationRepository;
    private final TransactionTemplate transactionTemplate;

    /** 在「標記已付款」的同一個交易內呼叫，確保已付款與待退款一起存進去；回傳紀錄 id */
    public Long open(Payment payment, String reason) {
        PaymentNotification record = PaymentNotification.builder()
                .payment(payment)
                .provider(payment.getProvider() == null ? "UNKNOWN" : payment.getProvider())
                .merchantOrderNo(payment.getMerchantOrderNo())
                .status(NotifyStatus.REFUND_PENDING)
                .message(reason)
                .build();
        notificationRepository.save(record);
        return record.getId();
    }

    /** 在交易外呼叫（退款要連外部金流）；不會丟例外，回傳處理結果說明 */
    public String execute(Long paymentId, Long recordId, String reason, Consumer<Payment> refund) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        try {
            refund.accept(payment);
        } catch (RuntimeException e) {
            // 逾時等狀況其實可能已退款成功，所以請店家先到金流後台確認，避免人工重複退款
            log.error("付款單 {} {}，自動退款失敗，請到金流後台確認後人工退款", paymentId, reason, e);
            String result = "自動退款失敗，需人工退款：" + e.getMessage();
            try {
                transactionTemplate.executeWithoutResult(tx -> close(recordId, NotifyStatus.REFUND_FAILED, reason + "，" + result));
            } catch (RuntimeException saveError) {
                log.error("付款單 {} 退款失敗的紀錄寫入失敗，紀錄停在 REFUND_PENDING", paymentId, saveError);
            }
            return result;
        }
        try {
            transactionTemplate.executeWithoutResult(tx -> {
                Payment latest = paymentRepository.findById(paymentId).orElseThrow();
                latest.setPaymentStatus(PaymentStatus.REFUNDED);
                paymentRepository.save(latest);
                close(recordId, NotifyStatus.REFUNDED, reason + "，已自動退款");
            });
        } catch (RuntimeException e) {
            log.error("付款單 {} 已退款成功，但狀態更新失敗，請人工改為已退款，不要再退一次", paymentId, e);
            return "已自動退款，但狀態更新失敗，需人工確認";
        }
        log.warn("付款單 {} {}，已自動退款", paymentId, reason);
        return "已自動退款";
    }

    private void close(Long recordId, String status, String message) {
        if (recordId == null) {
            return;
        }
        notificationRepository.findById(recordId).ifPresent(r -> {
            r.setStatus(status);
            r.setMessage(message.length() > 255 ? message.substring(0, 255) : message);
            notificationRepository.save(r);
        });
    }
}
