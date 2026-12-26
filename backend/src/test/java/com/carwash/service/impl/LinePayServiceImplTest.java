package com.carwash.service.impl;

import com.carwash.config.LinePayProperties;
import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.controller.dto.LinePayRequestResponse;
import com.carwash.entity.Member;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.repository.PaymentRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.service.AutoRefundService;
import com.carwash.service.LinePayClient;
import com.carwash.service.PaymentLock;
import com.carwash.service.ReservationMailNotifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class LinePayServiceImplTest {

    private static final String TX_ID = "2026111100000012345";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private LinePayClient client;
    private PaymentRepository paymentRepository;
    private ReservationRepository reservationRepository;
    private ReservationMailNotifier mailNotifier;
    private LinePayServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        LinePayProperties props = new LinePayProperties();
        props.setChannelId("1234567890");
        props.setChannelSecret("secret");
        props.setConfirmUrl("http://localhost:8081/api/payments/linepay/confirm");
        props.setCancelUrl("http://localhost:8081/api/payments/linepay/cancel");
        client = mock(LinePayClient.class);
        paymentRepository = mock(PaymentRepository.class);
        reservationRepository = mock(ReservationRepository.class);
        mailNotifier = mock(ReservationMailNotifier.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0)).doInTransaction(null));
        doAnswer(inv -> {
            ((Consumer<TransactionStatus>) inv.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PaymentLock lock = mock(PaymentLock.class);
        when(lock.callLocked(any(), any())).thenAnswer(inv -> {
            Payment p = paymentRepository.findById(inv.getArgument(0)).orElseThrow();
            return ((java.util.function.BiFunction<Payment, List<Payment>, ?>) inv.getArgument(1))
                    .apply(p, paymentRepository.findByReservationId(p.getReservation().getId()));
        });
        service = new LinePayServiceImpl(props, client, paymentRepository, reservationRepository, mailNotifier, tx, lock,
                new AutoRefundService(paymentRepository, mock(com.carwash.repository.PaymentNotificationRepository.class), tx));
    }

    private JsonNode json(String text) throws Exception {
        return objectMapper.readTree(text);
    }

    private Payment unpaidPayment() {
        Reservation reservation = Reservation.builder().id(1L).status(ReservationStatus.PENDING).build();
        Payment payment = Payment.builder().id(9L).reservation(reservation).amount(new BigDecimal("500.00"))
                .paymentMethod(PaymentMethod.LINE_PAY).paymentStatus(PaymentStatus.UNPAID)
                .provider(PaymentProviders.LINE_PAY).merchantOrderNo("LP1").providerTradeNo(TX_ID).build();
        when(paymentRepository.findByMerchantOrderNo("LP1")).thenReturn(Optional.of(payment));
        when(paymentRepository.findById(9L)).thenReturn(Optional.of(payment));
        when(paymentRepository.findByReservationId(1L)).thenReturn(List.of(payment));
        return payment;
    }

    @Test
    void signatureMatchesLinePaySpec() {
        // 預期值用 openssl 另外算：printf '%s' 'testSecret/v3/payments/request{"amount":100}nonce-123'
        //   | openssl dgst -sha256 -hmac testSecret -binary | base64
        assertThat(LinePayClient.signature("testSecret", "/v3/payments/request", "{\"amount\":100}", "nonce-123"))
                .isEqualTo("d92jK4GARtLn8BBhyNEHfH1Q2U6iYP+G4pTJnSsodis=");
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestPaymentSendsAmountAndSavesTransactionId() throws Exception {
        ServiceItem item = ServiceItem.builder().id(1L).name("精緻洗車").price(new BigDecimal("500")).build();
        Member member = Member.builder().id(3L).build();
        Reservation reservation = Reservation.builder().id(1L).member(member).serviceItem(item)
                .status(ReservationStatus.PENDING).totalAmount(new BigDecimal("500.00")).build();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));
        when(paymentRepository.findByReservationId(1L)).thenReturn(List.of());
        when(paymentRepository.save(any())).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(9L);
            }
            when(paymentRepository.findById(9L)).thenReturn(Optional.of(p));
            return p;
        });
        when(client.post(eq("/v3/payments/request"), any())).thenReturn(json("""
                {"returnCode":"0000","returnMessage":"Success.","info":{
                  "paymentUrl":{"web":"https://sandbox-web-pay.line.me/web/payment/wait?transactionReserveId=abc",
                                "app":"line://pay/payment/abc"},
                  "transactionId":2026111100000012345,"paymentAccessToken":"123"}}"""));

        LinePayRequestResponse res = service.requestPayment(1L, 3L);

        assertThat(res.getTransactionId()).isEqualTo(TX_ID);
        assertThat(res.getPaymentUrl()).startsWith("https://sandbox-web-pay.line.me");
        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(client).post(eq("/v3/payments/request"), body.capture());
        Map<String, Object> sent = (Map<String, Object>) body.getValue();
        assertThat(sent.get("amount")).isEqualTo(500);
        assertThat(sent.get("currency")).isEqualTo("TWD");
        assertThat((Map<String, String>) sent.get("redirectUrls"))
                .containsEntry("cancelUrl", "http://localhost:8081/api/payments/linepay/cancel?order=" + res.getOrderId());
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().getProviderTradeNo()).isEqualTo(TX_ID);
        assertThat(saved.getValue().getPaymentMethod()).isEqualTo(PaymentMethod.LINE_PAY);
    }

    @Test
    void redirectUrlFallsBackToAppBaseUrlDomain() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "appBaseUrl",
                "https://gta-charlie.duckdns.org/carwash");

        assertThat(service.redirectUrl("", "confirm"))
                .isEqualTo("https://gta-charlie.duckdns.org/api/payments/linepay/confirm");
        assertThat(service.redirectUrl(null, "cancel"))
                .isEqualTo("https://gta-charlie.duckdns.org/api/payments/linepay/cancel");
        assertThat(service.redirectUrl("http://localhost:8081/x", "confirm")).isEqualTo("http://localhost:8081/x");
    }

    @Test
    void requestPaymentRejectsOtherMembersReservation() {
        Reservation reservation = Reservation.builder().id(1L).member(Member.builder().id(3L).build())
                .status(ReservationStatus.PENDING).totalAmount(new BigDecimal("500")).build();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.requestPayment(1L, 99L)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(client);
    }

    @Test
    void confirmSuccessMarksPaidAndConfirmsReservation() throws Exception {
        Payment payment = unpaidPayment();
        when(client.post(eq("/v3/payments/" + TX_ID + "/confirm"), any()))
                .thenReturn(json("{\"returnCode\":\"0000\",\"returnMessage\":\"Success.\"}"));

        assertThat(service.confirm(TX_ID, "LP1")).isTrue();

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getTransactionNo()).isEqualTo(TX_ID);
        assertThat(payment.getReservation().getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        verify(mailNotifier).reservationConfirmed(payment.getReservation(), List.of(payment));
    }

    @Test
    void confirmRejectsMismatchedTransactionId() {
        Payment payment = unpaidPayment();

        assertThat(service.confirm("9999999999999999999", "LP1")).isFalse();

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        verifyNoInteractions(client);
    }

    @Test
    void confirmFailureFallsBackToCheckStatus() throws Exception {
        Payment payment = unpaidPayment();
        when(client.post(eq("/v3/payments/" + TX_ID + "/confirm"), any()))
                .thenReturn(json("{\"returnCode\":\"1172\",\"returnMessage\":\"Existing same orderId.\"}"));
        when(client.get("/v3/payments/requests/" + TX_ID + "/check"))
                .thenReturn(json("{\"returnCode\":\"0123\",\"returnMessage\":\"Success.\"}"));

        assertThat(service.confirm(TX_ID, "LP1")).isTrue();
        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void duplicatePaymentIsRefundedAutomatically() throws Exception {
        Payment payment = unpaidPayment();
        Payment cash = Payment.builder().id(8L).reservation(payment.getReservation()).amount(payment.getAmount())
                .paymentMethod(PaymentMethod.CASH).paymentStatus(PaymentStatus.PAID).build();
        when(paymentRepository.findByReservationId(1L)).thenReturn(List.of(cash, payment));
        when(client.post(eq("/v3/payments/" + TX_ID + "/confirm"), any()))
                .thenReturn(json("{\"returnCode\":\"0000\"}"));
        when(client.post(eq("/v3/payments/" + TX_ID + "/refund"), any()))
                .thenReturn(json("{\"returnCode\":\"0000\"}"));

        service.confirm(TX_ID, "LP1");

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(mailNotifier, never()).reservationConfirmed(any(), any());
    }

    @Test
    void cancelMarksUnpaidPaymentFailed() {
        Payment payment = unpaidPayment();

        service.cancel("LP1");

        assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void refundFailureThrows() throws Exception {
        Payment payment = unpaidPayment();
        when(client.post(eq("/v3/payments/" + TX_ID + "/refund"), any()))
                .thenReturn(json("{\"returnCode\":\"1150\",\"returnMessage\":\"Transaction record not found.\"}"));

        assertThatThrownBy(() -> service.refund(payment)).isInstanceOf(BusinessException.class);
    }

    @Test
    void queryCompletesAuthorizedPayment() throws Exception {
        Payment payment = unpaidPayment();
        payment.getReservation().setMember(Member.builder().id(3L).build());
        when(client.get(anyString())).thenReturn(json("{\"returnCode\":\"0110\"}"));
        when(client.post(eq("/v3/payments/" + TX_ID + "/confirm"), any()))
                .thenReturn(json("{\"returnCode\":\"0000\"}"));

        assertThat(service.queryPaymentStatus(9L, 3L).getPaymentStatus()).isEqualTo("PAID");
    }
}
