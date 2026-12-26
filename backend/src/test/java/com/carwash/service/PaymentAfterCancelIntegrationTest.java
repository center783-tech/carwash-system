package com.carwash.service;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Member;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.Vehicle;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ParkingZoneRepository;
import com.carwash.repository.PaymentRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.VehicleRepository;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 預約取消與付款成功交錯時不能「收了錢卻沒退款」；預約變成已確認時，確認信只寄一次。
 * 用真的資料庫（驗證鎖與交易）＋本機假的藍新／LINE Pay HTTP 伺服器，不會連到真實金流。
 */
@SpringBootTest
class PaymentAfterCancelIntegrationTest {

    private static final StoreCancelOperator OPERATOR = new StoreCancelOperator(1L, "staff", null);

    private static final String KEY = "12345678901234567890123456789012";
    private static final String IV = "1234567890123456";
    private static final String LINE_TX = "2026122300000000001";

    private static final AtomicInteger refundCalls = new AtomicInteger();
    private static final AtomicInteger queryCalls = new AtomicInteger();
    private static volatile boolean refundOk;
    private static volatile int queryHttpStatus;
    /** 查詢 API 的回應本文 */
    private static volatile String queryBody;
    private static volatile String lineCheckCode;
    /** LINE Pay Confirm 處理途中要做的事 */
    private static volatile Runnable duringConfirm = () -> { };
    private static HttpServer server;

    @DynamicPropertySource
    static void fakeProviders(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        }));
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            ex.getRequestBody().readAllBytes();
            int status = 200;
            String body;
            if (path.equals("/query")) {
                queryCalls.incrementAndGet();
                status = queryHttpStatus;
                body = queryBody;
            } else if (path.equals("/cancel") || path.endsWith("/refund")) {
                refundCalls.incrementAndGet();
                sleep(300); // 拉長退款時間，讓同時進來的重複通知撞在一起
                body = refundOk ? "{\"Status\":\"SUCCESS\",\"returnCode\":\"0000\"}"
                        : "{\"Status\":\"TRA10035\",\"Message\":\"fail\",\"returnCode\":\"1150\",\"returnMessage\":\"fail\"}";
            } else if (path.equals("/close")) {
                body = "{\"Status\":\"TRA10035\",\"Message\":\"fail\"}";
            } else if (path.endsWith("/check")) {
                queryCalls.incrementAndGet();
                body = "{\"returnCode\":\"" + lineCheckCode + "\"}";
            } else {
                duringConfirm.run();
                body = "{\"returnCode\":\"0000\"}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("newebpay.merchant-id", () -> "MS123");
        registry.add("newebpay.hash-key", () -> KEY);
        registry.add("newebpay.hash-iv", () -> IV);
        registry.add("newebpay.gateway-url", () -> base + "/gateway");
        registry.add("newebpay.query-url", () -> base + "/query");
        registry.add("newebpay.cancel-url", () -> base + "/cancel");
        registry.add("newebpay.close-url", () -> base + "/close");
        registry.add("newebpay.return-url", () -> base + "/return");
        registry.add("newebpay.notify-url", () -> base + "/notify");
        registry.add("linepay.api-url", () -> base);
        registry.add("linepay.channel-id", () -> "test");
        registry.add("linepay.channel-secret", () -> "test");
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    /** 不可寄出真實信件 */
    @MockitoBean MailService mailService;
    @Autowired NewebPayService newebPayService;
    @Autowired LinePayService linePayService;
    @Autowired ReservationService reservationService;
    @Autowired PaymentService paymentService;
    @Autowired ParkingZoneRepository parkingZoneRepository;
    @Autowired UnpaidReservationScheduler scheduler;
    @Autowired MemberRepository memberRepository;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired ServiceItemRepository serviceItemRepository;
    @Autowired ReservationRepository reservationRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired WebApplicationContext context;
    @Autowired JwtTokenProvider jwtTokenProvider;

    private Member member;
    private Vehicle vehicle;
    private Reservation reservation;
    private String orderNo;

    @BeforeEach
    void setUp() {
        refundCalls.set(0);
        queryCalls.set(0);
        refundOk = true;
        duringConfirm = () -> { };
        queryHttpStatus = 200;
        queryBody = "{\"Status\":\"TRA10021\",\"Message\":\"查無該筆交易\"}";
        lineCheckCode = "0000";
        orderNo = "CWT" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);

        member = memberRepository.save(Member.builder()
                .username("it_pay_" + orderNo).password("x").phone("0912345678")
                .email("pay-test@example.invalid").build());
        vehicle = vehicleRepository.save(Vehicle.builder().member(member).plateNumber("PAY-1234").build());
        reservation = reservationRepository.save(Reservation.builder().member(member).vehicle(vehicle)
                .serviceItem(serviceItemRepository.findAll().get(0))
                .reservationDate(LocalDate.now().plusDays(3)).timeSlotStart(LocalTime.of(10, 0))
                .timeSlotEnd(LocalTime.of(11, 0)).totalAmount(new BigDecimal("500")).build());
    }

    @AfterEach
    void cleanUp() {
        Long id = reservation.getId();
        jdbc.update("delete n from payment_notifications n join payments p on p.id = n.payment_id where p.reservation_id = ?", id);
        jdbc.update("delete from payments where reservation_id = ?", id);
        jdbc.update("delete from reservations where id = ?", id);
        jdbc.update("delete from vehicles where id = ?", vehicle.getId());
        jdbc.update("delete from members where id = ?", member.getId());
    }

    // ------------------------------------------------------------------ 取消後才付款成功（藍新）

    @Test
    void cancelledThenPaid_isRefunded() throws Exception {
        Payment payment = payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        reservationService.cancel(reservation.getId(), OPERATOR);

        newebPayService.handleNotify(successNotify());

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(refundCalls).hasValue(1);
        assertThat(notificationStatuses(payment)).contains("REFUNDED");
    }

    @RepeatedTest(5)
    void repeatedAndConcurrentNotifies_refundOnlyOnce() throws Exception {
        Payment payment = payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        reservationService.cancel(reservation.getId(), OPERATOR);
        String body = successNotify();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Callable<Void> notify = () -> {
                newebPayService.handleNotify(body);
                return null;
            };
            for (var f : pool.invokeAll(List.of(notify, notify, notify, notify))) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        newebPayService.handleNotify(body); // 退款完成後藍新又重送

        assertThat(refundCalls).hasValue(1);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
    }

    /** 走完整 HTTP 流程（Security、open-in-view 的共用 session）：會員取消 → 藍新通知付款成功 → 重送 */
    @Test
    void overHttp_cancelThenNotify_isRefundedOnce() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class)).build();
        Payment payment = payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        mvc.perform(put("/api/reservations/" + reservation.getId() + "/cancel").header("Authorization",
                "Bearer " + jwtTokenProvider.generateToken(UserPrincipal.fromMember(member)))).andExpect(status().isOk());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/payments/newebpay/notify").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .content(successNotify())).andExpect(status().isOk());
        }

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refundCalls).hasValue(1);
        // 取消信只寄一次，之後的付款通知與退款不會重寄；取消當下還沒付款，所以不提退款
        verify(mailService, after(300).times(1)).sendEmail(eq("pay-test@example.invalid"), contains("已取消"),
                argThat(body -> !body.contains("退款")));
        verifyNoMoreInteractions(mailService);
    }

    /** 不論誰先完成，錢都不能留在已取消的預約上，也不能退兩次 */
    @RepeatedTest(5)
    void cancelRacingWithNotify_neverKeepsMoney() throws Exception {
        Payment payment = payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        String body = successNotify();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var notify = pool.submit(() -> newebPayService.handleNotify(body));
            var cancel = pool.submit(() -> reservationService.cancel(reservation.getId(), OPERATOR));
            notify.get();
            cancel.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refundCalls).hasValue(1);
    }

    @Test
    void refundFailure_isTraceableAndNotRetriedByRepeatedNotify() throws Exception {
        refundOk = false;
        Payment payment = payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        reservationService.cancel(reservation.getId(), OPERATOR);

        newebPayService.handleNotify(successNotify());
        newebPayService.handleNotify(successNotify());

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID); // 錢還在店家手上，如實呈現
        assertThat(notificationStatuses(payment)).contains("REFUND_FAILED");
        assertThat(refundCalls).hasValue(1);
    }

    @Test
    void paymentForm_hasTradeLimit() throws Exception {
        var form = newebPayService.createPaymentForm(reservation.getId(), member.getId(), PaymentMethod.CREDIT_CARD);

        assertThat(crypt(Cipher.DECRYPT_MODE, HexFormat.of().parseHex(form.getTradeInfo()))).contains("&TradeLimit=900&");
    }

    // ------------------------------------------------------------------ 逾時自動取消前先查詢

    @Test
    void timeout_providerSaysPaid_confirmsInsteadOfCancelling() throws Exception {
        queryBody = queryResult("1");
        Payment payment = overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(refundCalls).hasValue(0);
    }

    @Test
    void timeout_queryFails_doesNotCancel() {
        queryHttpStatus = 500;
        Payment payment = overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.UNPAID);
    }

    @Test
    void timeout_queryLocked_doesNotCancel() {
        queryBody = "{\"Status\":\"TRA10071\",\"Message\":\"已鎖定交易查詢功能\"}";
        overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    void timeout_providerSaysUnpaid_cancels() throws Exception {
        queryBody = queryResult("0");
        Payment payment = overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.FAILED);
        assertThat(queryCalls.get()).isPositive();
    }

    @Test
    void timeout_providerHasNoSuchTrade_cancels() {
        overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(queryCalls.get()).isPositive();
    }

    @Test
    void timeout_paymentPageStillValid_waits() {
        overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        // 預約早就超過 2 小時，但會員剛剛才重新開啟付款頁
        payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD, "CWN" + orderNo.substring(3));

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    // ------------------------------------------------------------------ LINE Pay

    @Test
    void linePay_completedAfterCancel_isRefunded() {
        Payment payment = payment(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);
        reservationService.cancel(reservation.getId(), OPERATOR);
        lineCheckCode = "0123"; // LINE Pay 端其實已扣款

        linePayService.queryPaymentStatus(payment.getId(), member.getId());
        linePayService.queryPaymentStatus(payment.getId(), member.getId());

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(refundCalls).hasValue(1);
    }

    /** 使用者授權後 Confirm 還在途中，預約就被取消：扣款成功後要退款，且不能告訴使用者付款成功 */
    @Test
    void linePay_cancelledWhileConfirming_isRefunded() throws Exception {
        Payment payment = payment(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);
        duringConfirm = () -> reservationService.cancel(reservation.getId(), OPERATOR);

        boolean paid = linePayService.confirm(LINE_TX, orderNo);

        assertThat(paid).isFalse();
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refundCalls).hasValue(1);
    }

    @Test
    void linePay_refundFailure_isTraceable() {
        refundOk = false;
        Payment payment = payment(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);
        reservationService.cancel(reservation.getId(), OPERATOR);
        lineCheckCode = "0123";

        linePayService.queryPaymentStatus(payment.getId(), member.getId());
        linePayService.queryPaymentStatus(payment.getId(), member.getId());

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
        assertThat(notificationStatuses(payment)).containsExactly("REFUND_FAILED");
        assertThat(refundCalls).hasValue(1);
    }

    @Test
    void linePay_timeout_notAuthorized_cancels() {
        overdue(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(queryCalls.get()).isPositive();
    }

    @Test
    void linePay_timeout_completed_confirmsInsteadOfCancelling() {
        lineCheckCode = "0123";
        Payment payment = overdue(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);

        runScheduler();

        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void linePay_timeout_unknownResult_doesNotCancel() {
        lineCheckCode = "9000";
        overdue(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    // ------------------------------------------------------------------ 確認信：待確認變成已確認時寄一次，其他時候都不寄

    @Test
    void creatingReservationOrStartingPayment_sendsNoMail() throws Exception {
        ParkingZone zone = parkingZoneRepository.save(ParkingZone.builder().branchId(1L).name("it" + orderNo).capacity(1).status(1).build());
        Reservation created = reservationService.createReservation(member.getId(), vehicle.getId(),
                List.of(shortService().getId()), null, zone.getId(), LocalDate.now().plusDays(4), LocalTime.of(10, 10), null, null);
        try {
            assertThat(created.getStatus()).isEqualTo(ReservationStatus.PENDING);
            newebPayService.createPaymentForm(created.getId(), member.getId(), PaymentMethod.CREDIT_CARD);
            paymentService.createCashPayment(created.getId(), member.getId());

            verify(mailService, after(300).never()).sendEmail(any(), any(), any());
        } finally {
            jdbc.update("delete from payments where reservation_id = ?", created.getId());
            jdbc.update("delete from reservation_services where reservation_id = ?", created.getId());
            jdbc.update("delete from reservations where id = ?", created.getId());
            jdbc.update("delete from parking_zones where id = ?", zone.getId());
        }
    }

    @RepeatedTest(3)
    void newebPay_repeatedAndConcurrentNotifies_sendOneMail() throws Exception {
        payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        String body = successNotify();

        assertThat(inParallel(4, () -> newebPayService.handleNotify(body))).isEqualTo(4);
        newebPayService.handleNotify(body);

        assertOneConfirmedMail("付款狀態：已付款 NT$500");
    }

    @Test
    void newebPay_failedPayment_sendsNoMail() throws Exception {
        payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        newebPayService.handleNotify(notify("MPG03009"));

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        verify(mailService, after(300).never()).sendEmail(any(), any(), any());
    }

    /** 通知遺失、排程補查才發現已付款，也要寄 */
    @Test
    void newebPay_paidFoundByScheduler_sendsOneMail() throws Exception {
        queryBody = queryResult("1");
        overdue(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);

        runScheduler();
        newebPayService.handleNotify(successNotify()); // 通知遲到

        assertOneConfirmedMail("付款狀態：已付款 NT$500");
    }

    @Test
    void linePay_repeatedConfirmAndQuery_sendOneMail() {
        Payment payment = payment(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);

        assertThat(linePayService.confirm(LINE_TX, orderNo)).isTrue();
        linePayService.confirm(LINE_TX, orderNo);
        linePayService.queryPaymentStatus(payment.getId(), member.getId());

        assertOneConfirmedMail("付款狀態：已付款 NT$500");
    }

    @Test
    void linePay_cancelledOnPaymentPage_sendsNoMail() {
        payment(PaymentProviders.LINE_PAY, PaymentMethod.LINE_PAY);

        linePayService.cancel(orderNo);

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        verify(mailService, after(300).never()).sendEmail(any(), any(), any());
    }

    @Test
    void storeConfirm_thenConfirmAgainAndReassign_sendsOneMail() {
        reservationService.confirm(reservation.getId(), null);
        reservationService.confirm(reservation.getId(), null);
        reservationService.assignEmployee(reservation.getId(), null);
        paymentService.collectCash(reservation.getId()); // 確認後才收現金

        assertOneConfirmedMail("目前狀態：已確認\n\n");
    }

    @Test
    void collectCash_thenConfirm_sendsOneMail() {
        paymentService.collectCash(reservation.getId());
        reservationService.confirm(reservation.getId(), null);

        assertOneConfirmedMail("付款狀態：已付款 NT$500");
    }

    /** 店家連點、兩台同時按，或剛好和付款通知同時進來：後到的會失敗或略過，信只有一封 */
    @RepeatedTest(5)
    void confirmRacing_sendsOneMail() throws Exception {
        payment(PaymentProviders.NEWEBPAY, PaymentMethod.CREDIT_CARD);
        String body = successNotify();

        assertThat(inParallel(4, () -> {
            if (Thread.currentThread().getName().endsWith("1")) {
                newebPayService.handleNotify(body);
            } else {
                reservationService.confirm(reservation.getId(), null);
            }
        })).isPositive();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertOneConfirmedMail("您的洗車預約已確認");
    }

    private void assertOneConfirmedMail(String content) {
        verify(mailService, after(400).times(1)).sendEmail(eq("pay-test@example.invalid"), eq("【洗車預約系統】預約已確認"),
                contains(content));
        verifyNoMoreInteractions(mailService);
    }

    /** 同時執行 n 次，回傳成功的次數 */
    private int inParallel(int n, ThrowingRunnable action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CyclicBarrier start = new CyclicBarrier(n);
        AtomicInteger ok = new AtomicInteger();
        try {
            Callable<Void> task = () -> {
                start.await();
                try {
                    action.run();
                    ok.incrementAndGet();
                } catch (ConcurrencyFailureException e) {
                    // 版本衝突：畫面會請店家重新整理
                }
                return null;
            };
            for (var f : pool.invokeAll(Collections.nCopies(n, task))) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        return ok.get();
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private ServiceItem shortService() {
        return serviceItemRepository.findAll().stream()
                .filter(s -> s.getBranchId() == 1L && s.getDurationMinutes() <= 100).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ 工具

    /** 略過 ShedLock 的 AOP（它會讓 20 秒內的第二次呼叫直接跳過） */
    private void runScheduler() {
        AopTestUtils.<UnpaidReservationScheduler>getTargetObject(scheduler).cancelUnpaidCreditCardReservations();
    }

    private Payment payment(String provider, PaymentMethod method) {
        return payment(provider, method, orderNo);
    }

    private Payment payment(String provider, PaymentMethod method, String merchantOrderNo) {
        return paymentRepository.save(Payment.builder().reservation(reservation).amount(new BigDecimal("500"))
                .paymentMethod(method).provider(provider).merchantOrderNo(merchantOrderNo)
                .providerTradeNo(PaymentProviders.LINE_PAY.equals(provider) ? LINE_TX : null).build());
    }

    /** 3 小時前建立的預約與付款單 */
    private Payment overdue(String provider, PaymentMethod method) {
        Payment payment = payment(provider, method);
        LocalDateTime old = LocalDateTime.now().minusHours(3);
        jdbc.update("update payments set created_at = ? where id = ?", old, payment.getId());
        jdbc.update("update reservations set created_at = ? where id = ?", old, reservation.getId());
        return payment;
    }

    private PaymentStatus paymentStatus(Payment payment) {
        return paymentRepository.findById(payment.getId()).orElseThrow().getPaymentStatus();
    }

    private ReservationStatus reservationStatus() {
        return reservationRepository.findById(reservation.getId()).orElseThrow().getStatus();
    }

    private List<String> notificationStatuses(Payment payment) {
        return jdbc.queryForList("select status from payment_notifications where payment_id = ?", String.class, payment.getId());
    }

    private String queryResult(String tradeStatus) throws Exception {
        String checkCode = sha("HashIV=" + IV + "&Amt=500&MerchantID=MS123&MerchantOrderNo=" + orderNo
                + "&TradeNo=T1&HashKey=" + KEY);
        return "{\"Status\":\"SUCCESS\",\"Message\":\"查詢成功\",\"Result\":{\"MerchantID\":\"MS123\",\"Amt\":500,"
                + "\"TradeNo\":\"T1\",\"MerchantOrderNo\":\"" + orderNo + "\",\"TradeStatus\":\"" + tradeStatus
                + "\",\"PaymentType\":\"CREDIT\",\"CheckCode\":\"" + checkCode + "\"}}";
    }

    private String successNotify() throws Exception {
        return notify("SUCCESS");
    }

    private String notify(String status) throws Exception {
        byte[] src = ("{\"Status\":\"" + status + "\",\"Message\":\"授權結果\",\"Result\":{\"Amt\":500,\"TradeNo\":\"T1\","
                + "\"MerchantOrderNo\":\"" + orderNo + "\"}}").getBytes(StandardCharsets.UTF_8);
        int pad = 32 - src.length % 32;
        byte[] padded = Arrays.copyOf(src, src.length + pad);
        Arrays.fill(padded, src.length, padded.length, (byte) pad);
        String info = HexFormat.of().formatHex(cipher(Cipher.ENCRYPT_MODE).doFinal(padded));
        return "TradeInfo=" + info + "&TradeSha=" + sha("HashKey=" + KEY + "&" + info + "&HashIV=" + IV);
    }

    private static String crypt(int mode, byte[] data) throws Exception {
        return new String(cipher(mode).doFinal(data), StandardCharsets.UTF_8);
    }

    private static Cipher cipher(int mode) throws Exception {
        Cipher c = Cipher.getInstance("AES/CBC/NoPadding");
        c.init(mode, new SecretKeySpec(KEY.getBytes(), "AES"), new IvParameterSpec(IV.getBytes()));
        return c;
    }

    private static String sha(String s) throws Exception {
        return HexFormat.of().withUpperCase()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
