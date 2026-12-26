package com.carwash.service.impl;

import com.carwash.config.LinePayProperties;
import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.controller.dto.LinePayRequestResponse;
import com.carwash.controller.dto.LinePayStatusResponse;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.PaymentRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.service.AutoRefundService;
import com.carwash.service.LinePayClient;
import com.carwash.service.LinePayService;
import com.carwash.service.PaymentLock;
import com.carwash.service.ReservationMailNotifier;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * LINE Pay 線上付款 API v3。
 * 流程：Request API 取得付款頁 → 使用者在 LINE Pay 授權 → 瀏覽器被導回 confirmUrl → 後端呼叫 Confirm API 才真正扣款；
 * confirmUrl 沒被呼叫到（例如使用者授權後關掉頁面）時，可用 Check Payment Status API 補查並補做 Confirm。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LinePayServiceImpl implements LinePayService {

    static final String SUCCESS = "0000";
    /** Check Payment Status：授權完成，等待 Confirm */
    static final String CHECK_AUTHORIZED = "0110";
    /** Check Payment Status：使用者取消或逾時 */
    static final String CHECK_CANCELLED = "0121";
    /** Check Payment Status：付款失敗 */
    static final String CHECK_FAILED = "0122";
    /** Check Payment Status：已完成付款（Confirm 過了） */
    static final String CHECK_COMPLETED = "0123";
    /** Refund：此交易已經退款過 */
    static final String REFUND_ALREADY_DONE = "1165";

    private static final String CURRENCY = "TWD";
    private static final String ORDER_NO_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final LinePayProperties props;
    private final LinePayClient client;
    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationMailNotifier mailNotifier;
    private final TransactionTemplate transactionTemplate;
    private final PaymentLock paymentLock;
    private final AutoRefundService autoRefundService;

    /** 前端網址（例如 https://gta-charlie.duckdns.org/carwash）；沒設定 confirmUrl / cancelUrl 時取它的網域組出後端網址 */
    @Value("${app.base-url:http://localhost:5300/carwash}")
    private String appBaseUrl;

    // ------------------------------------------------------------------ Request

    @Override
    public LinePayRequestResponse requestPayment(Long reservationId, Long memberId) {
        // 先在交易內檢查並建立付款單，呼叫 LINE Pay 放在交易外，避免外部 API 慢時佔住資料庫連線
        PendingRequest pending = transactionTemplate.execute(tx -> {
            Reservation reservation = reservationRepository.findById(reservationId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Reservation", reservationId));
            if (!reservation.getMember().getId().equals(memberId)) {
                throw new BusinessException("無權限為此預約付款");
            }
            if (reservation.getStatus() != ReservationStatus.PENDING) {
                throw new BusinessException("此預約目前狀態無法付款");
            }
            boolean alreadyPaid = paymentRepository.findByReservationId(reservationId).stream()
                    .anyMatch(p -> p.getPaymentStatus() == PaymentStatus.PAID);
            if (alreadyPaid) {
                throw new BusinessException("此預約已完成付款");
            }
            int amount = toIntAmount(reservation.getTotalAmount());
            if (amount < 1) {
                throw new BusinessException("付款金額必須大於 0");
            }
            // LINE Pay 的 orderId 不能重複，所以每次重新付款都開新的付款單
            Payment payment = paymentRepository.save(Payment.builder()
                    .reservation(reservation)
                    .amount(reservation.getTotalAmount())
                    .paymentMethod(PaymentMethod.LINE_PAY)
                    .paymentStatus(PaymentStatus.UNPAID)
                    .provider(PaymentProviders.LINE_PAY)
                    .merchantOrderNo(generateOrderId())
                    .build());
            return new PendingRequest(payment.getId(), payment.getMerchantOrderNo(), reservationId, amount,
                    truncate(reservation.serviceNames(), 100));
        });

        Map<String, Object> product = new LinkedHashMap<>();
        product.put("name", pending.productName().isBlank() ? "洗車服務" : pending.productName());
        product.put("quantity", 1);
        product.put("price", pending.amount());

        Map<String, Object> pkg = new LinkedHashMap<>();
        pkg.put("id", "reservation-" + pending.reservationId());
        pkg.put("amount", pending.amount());
        pkg.put("name", "洗車預約");
        pkg.put("products", List.of(product));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", pending.amount());
        body.put("currency", CURRENCY);
        body.put("orderId", pending.orderId());
        body.put("packages", List.of(pkg));
        // confirmUrl 會由 LINE Pay 自動加上 transactionId、orderId；cancelUrl 自己帶 order 參數才知道是哪一筆
        body.put("redirectUrls", Map.of(
                "confirmUrl", redirectUrl(props.getConfirmUrl(), "confirm"),
                "cancelUrl", appendQuery(redirectUrl(props.getCancelUrl(), "cancel"), "order", pending.orderId())));

        JsonNode res;
        try {
            res = client.post("/v3/payments/request", body);
        } catch (BusinessException e) {
            markFailed(pending.paymentId());
            throw e;
        }
        String returnCode = res.path("returnCode").asText();
        if (!SUCCESS.equals(returnCode)) {
            log.warn("LINE Pay Request 失敗 orderId={} returnCode={} message={}",
                    pending.orderId(), returnCode, res.path("returnMessage").asText());
            markFailed(pending.paymentId());
            throw new BusinessException("建立 LINE Pay 付款失敗（" + returnCode + " "
                    + res.path("returnMessage").asText() + "）");
        }

        JsonNode info = res.path("info");
        String transactionId = info.path("transactionId").asText();
        transactionTemplate.executeWithoutResult(tx -> {
            Payment payment = paymentRepository.findById(pending.paymentId()).orElseThrow();
            payment.setProviderTradeNo(transactionId);
            paymentRepository.save(payment);
        });
        return new LinePayRequestResponse(pending.paymentId(), pending.orderId(), transactionId,
                info.path("paymentUrl").path("web").asText(null),
                info.path("paymentUrl").path("app").asText(null));
    }

    private record PendingRequest(Long paymentId, String orderId, Long reservationId, int amount,
                                  String productName) {
    }

    // ------------------------------------------------------------------ Confirm / Cancel

    @Override
    public boolean confirm(String transactionId, String orderId) {
        Payment payment = orderId == null ? null : paymentRepository.findByMerchantOrderNo(orderId).orElse(null);
        if (payment == null || !PaymentProviders.LINE_PAY.equals(payment.getProvider())) {
            log.warn("LINE Pay Confirm 找不到付款單 orderId={}", orderId);
            return false;
        }
        // 防止有人拿別筆的 transactionId 來對這張單做 Confirm
        if (transactionId == null || !transactionId.equals(payment.getProviderTradeNo())) {
            log.warn("LINE Pay Confirm transactionId 不符 orderId={} 收到={} 應為={}",
                    orderId, transactionId, payment.getProviderTradeNo());
            return false;
        }
        if (payment.getPaymentStatus() == PaymentStatus.PAID) {
            return true; // 使用者重新整理導回頁
        }
        if (payment.getPaymentStatus() != PaymentStatus.UNPAID) {
            log.warn("LINE Pay Confirm 付款單狀態不是未付款 paymentId={} status={}",
                    payment.getId(), payment.getPaymentStatus());
            return false;
        }
        return doConfirm(payment);
    }

    /** 呼叫 Confirm API；失敗時再用 Check API 確認實際狀態（例如已經 Confirm 過）。回傳是否付款成功且沒有被退款 */
    private boolean doConfirm(Payment payment) {
        String transactionId = payment.getProviderTradeNo();
        JsonNode res = client.post("/v3/payments/" + transactionId + "/confirm",
                Map.of("amount", toIntAmount(payment.getAmount()), "currency", CURRENCY));
        String returnCode = res.path("returnCode").asText();
        if (SUCCESS.equals(returnCode)) {
            return applyPaid(payment.getId());
        }
        log.warn("LINE Pay Confirm 失敗 paymentId={} returnCode={} message={}",
                payment.getId(), returnCode, res.path("returnMessage").asText());
        String status = checkStatus(transactionId);
        if (CHECK_COMPLETED.equals(status)) {
            return applyPaid(payment.getId());
        }
        if (CHECK_CANCELLED.equals(status) || CHECK_FAILED.equals(status)) {
            markFailed(payment.getId());
        }
        return false;
    }

    @Override
    public void cancel(String orderId) {
        if (orderId == null) {
            return;
        }
        paymentRepository.findByMerchantOrderNo(orderId)
                .filter(p -> PaymentProviders.LINE_PAY.equals(p.getProvider()))
                .ifPresent(p -> markFailed(p.getId()));
    }

    // ------------------------------------------------------------------ 查詢

    @Override
    public LinePayStatusResponse queryPaymentStatus(Long paymentId, Long memberId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Payment", paymentId));
        Long ownerId = transactionTemplate.execute(tx ->
                paymentRepository.findById(paymentId).orElseThrow().getReservation().getMember().getId());
        if (!ownerId.equals(memberId) || !PaymentProviders.LINE_PAY.equals(payment.getProvider())
                || payment.getProviderTradeNo() == null) {
            throw new BusinessException("無權限查詢此付款單");
        }

        String status = checkAndSync(payment);

        return transactionTemplate.execute(tx -> {
            Payment latest = paymentRepository.findById(paymentId).orElseThrow();
            return new LinePayStatusResponse(latest.getId(), latest.getMerchantOrderNo(),
                    latest.getProviderTradeNo(), latest.getPaymentStatus().name(),
                    latest.getReservation().getStatus().name(), status, statusMessage(status));
        });
    }

    @Override
    public boolean confirmUnpaid(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        if (payment.getProviderTradeNo() == null) {
            return true; // 沒拿到 LINE Pay 交易序號就不可能 Confirm，也就不會扣款
        }
        String status = checkAndSync(payment);
        return SUCCESS.equals(status) || CHECK_CANCELLED.equals(status) || CHECK_FAILED.equals(status);
    }

    /** 查詢 LINE Pay 並同步付款單，回傳查詢當下的 returnCode */
    private String checkAndSync(Payment payment) {
        String status = checkStatus(payment.getProviderTradeNo());
        if (CHECK_COMPLETED.equals(status)) {
            applyPaid(payment.getId()); // 已作廢（預約取消）的單也要處理：錢其實已經扣了
        } else if (payment.getPaymentStatus() == PaymentStatus.UNPAID) {
            if (CHECK_AUTHORIZED.equals(status)) {
                doConfirm(payment); // 已授權但還沒 Confirm：補做扣款
            } else if (CHECK_CANCELLED.equals(status) || CHECK_FAILED.equals(status)) {
                markFailed(payment.getId());
            }
        }
        return status;
    }

    /** 回傳 Check Payment Status 的 returnCode */
    private String checkStatus(String transactionId) {
        JsonNode res = client.get("/v3/payments/requests/" + transactionId + "/check");
        return res.path("returnCode").asText();
    }

    private String statusMessage(String returnCode) {
        return switch (returnCode) {
            case SUCCESS -> "尚未完成授權";
            case CHECK_AUTHORIZED -> "已授權，等待扣款";
            case CHECK_CANCELLED -> "使用者取消或逾時";
            case CHECK_FAILED -> "付款失敗";
            case CHECK_COMPLETED -> "付款完成";
            default -> "LINE Pay 回傳 " + returnCode;
        };
    }

    // ------------------------------------------------------------------ 退款

    @Override
    public void refund(Payment payment) {
        if (payment.getProviderTradeNo() == null) {
            throw new BusinessException("LINE Pay 付款單沒有交易序號，無法退款");
        }
        JsonNode res = client.post("/v3/payments/" + payment.getProviderTradeNo() + "/refund",
                Map.of("refundAmount", toIntAmount(payment.getAmount())));
        String returnCode = res.path("returnCode").asText();
        if (SUCCESS.equals(returnCode) || REFUND_ALREADY_DONE.equals(returnCode)) {
            return;
        }
        log.warn("LINE Pay 退款失敗 paymentId={} returnCode={} message={}",
                payment.getId(), returnCode, res.path("returnMessage").asText());
        throw new BusinessException("LINE Pay 退款失敗，請聯絡店家處理（" + returnCode + " "
                + res.path("returnMessage").asText() + "）");
    }

    // ------------------------------------------------------------------ 共用

    /**
     * 標記已付款；若預約已取消，或同預約已經有別筆付款成功（重複扣款），自動退款這筆。
     * 回傳這筆付款是否有效（被退款則為 false）。
     */
    private boolean applyPaid(Long paymentId) {
        PaidOutcome outcome = paymentLock.callLocked(paymentId, (payment, siblings) -> {
            if (payment.getPaymentStatus() == PaymentStatus.PAID || payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                // 已經處理過（例如同時有兩個請求），不再退款一次
                return new PaidOutcome(payment.getPaymentStatus() == PaymentStatus.PAID, null, null);
            }
            // UNPAID，或 Confirm 途中預約被取消而作廢的 FAILED：錢都已經扣了
            return markPaid(payment, siblings);
        });
        if (outcome.refundReason() != null) {
            autoRefundService.execute(paymentId, outcome.refundRecordId(), outcome.refundReason(), this::refund);
        }
        return outcome.valid();
    }

    /** valid：付款有效；refundReason：這筆錢不該收、需要退款時才有值 */
    private record PaidOutcome(boolean valid, Long refundRecordId, String refundReason) {
    }

    /**
     * 必須在交易內、鎖住預約後呼叫：付款單標記已付款，並把待付款的預約改為已確認，
     * 同時作廢同預約還沒收款的現場付現單。
     * 若預約已取消或同預約已經有別筆付款成功，仍標記 PAID，但不動預約，並建立待退款紀錄讓呼叫端在交易外退款。
     */
    private PaidOutcome markPaid(Payment payment, List<Payment> siblings) {
        Reservation reservation = payment.getReservation();
        boolean duplicate = siblings.stream()
                .anyMatch(p -> !p.getId().equals(payment.getId()) && p.getPaymentStatus() == PaymentStatus.PAID);

        payment.setPaymentStatus(PaymentStatus.PAID);
        payment.setPaidAt(LocalDateTime.now());
        payment.setTransactionNo(payment.getProviderTradeNo());
        paymentRepository.save(payment);
        if (duplicate || reservation.getStatus() == ReservationStatus.CANCELLED) {
            String reason = duplicate ? "重複付款" : "預約取消後才付款成功";
            return new PaidOutcome(false, autoRefundService.open(payment, reason), reason);
        }

        siblings.stream()
                .filter(p -> p.getPaymentMethod() == PaymentMethod.CASH && p.getPaymentStatus() == PaymentStatus.UNPAID)
                .forEach(p -> {
                    p.setPaymentStatus(PaymentStatus.FAILED);
                    paymentRepository.save(p);
                });
        if (reservation.getStatus() == ReservationStatus.PENDING) {
            reservation.setStatus(ReservationStatus.CONFIRMED);
            reservationRepository.save(reservation);
            mailNotifier.reservationConfirmed(reservation, List.of(payment));
        }
        return new PaidOutcome(true, null, null);
    }

    /** 也要上鎖：不能把同時間剛付款成功的單蓋成 FAILED */
    private void markFailed(Long paymentId) {
        paymentLock.callLocked(paymentId, (payment, siblings) -> {
            if (payment.getPaymentStatus() == PaymentStatus.UNPAID) {
                payment.setPaymentStatus(PaymentStatus.FAILED);
                paymentRepository.save(payment);
            }
            return null;
        });
    }

    /** LINE Pay TWD 只收整數元；有小數就無條件進位避免少收 */
    private int toIntAmount(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.CEILING).intValueExact();
    }

    /** 不可重複、最長 100 字元（付款單欄位 30）：LP + yyMMddHHmmss + 8 碼亂數 */
    private String generateOrderId() {
        StringBuilder sb = new StringBuilder("LP")
                .append(DateTimeFormatter.ofPattern("yyMMddHHmmss").format(LocalDateTime.now()));
        for (int i = 0; i < 8; i++) {
            sb.append(ORDER_NO_CHARS.charAt(ThreadLocalRandom.current().nextInt(ORDER_NO_CHARS.length())));
        }
        return sb.toString();
    }

    /** 有設定就用設定值，否則用前端網址的網域（API 與前端同網域，經 Nginx 或 Vite proxy 轉到後端） */
    String redirectUrl(String configured, String action) {
        if (StringUtils.hasText(configured)) {
            return configured;
        }
        URI base = URI.create(appBaseUrl);
        return base.getScheme() + "://" + base.getRawAuthority() + "/api/payments/linepay/" + action;
    }

    private String appendQuery(String url, String key, String value) {
        return url + (url.contains("?") ? "&" : "?") + key + "=" + UriUtils.encode(value, StandardCharsets.UTF_8);
    }

    private String truncate(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}
