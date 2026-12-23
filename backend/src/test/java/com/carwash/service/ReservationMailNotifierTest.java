package com.carwash.service;

import com.carwash.constant.CancelReason;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Member;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.Vehicle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ReservationMailNotifierTest {

    private MailService mailService;
    private ReservationMailNotifier notifier;

    @BeforeEach
    void setUp() {
        mailService = mock(MailService.class);
        notifier = new ReservationMailNotifier(mailService, "https://example.test/carwash/");
    }

    @AfterEach
    void tearDown() {
        notifier.shutdown();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private Reservation reservation(String email) {
        Member member = Member.builder().id(1L).username("member1").realName("王小明").email(email).build();
        return Reservation.builder()
                .id(42L)
                .member(member)
                .vehicle(Vehicle.builder().plateNumber("ABC-1234").build())
                .services(List.of(
                        ServiceItem.builder().name("精緻洗車").build(),
                        ServiceItem.builder().name("打蠟").build()))
                .zone(ParkingZone.builder().name("A 區").build())
                .reservationDate(LocalDate.of(2026, 11, 12))
                .timeSlotStart(LocalTime.of(10, 0))
                .timeSlotEnd(LocalTime.of(11, 30))
                .totalAmount(new BigDecimal("800.00"))
                .status(ReservationStatus.PENDING)
                .build();
    }

    @Test
    void reservationCreated_sendsDetails() {
        notifier.reservationCreated(reservation("a@example.test"));

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(2000)).sendEmail(eq("a@example.test"), subject.capture(), body.capture());
        assertThat(subject.getValue()).contains("預約成功");
        assertThat(body.getValue())
                .contains("王小明 您好")
                .contains("預約編號：42")
                .contains("2026/11/12（週四）")
                .contains("10:00 ~ 11:30")
                .contains("ABC-1234")
                .contains("精緻洗車、打蠟")
                .contains("NT$800")
                .contains("待確認")
                .contains("https://example.test/carwash/reservations");
    }

    @Test
    void reservationConfirmed_sendsConfirmedMail() {
        notifier.reservationConfirmed(reservation("a@example.test"));

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(2000)).sendEmail(eq("a@example.test"), subject.capture(), anyString());
        assertThat(subject.getValue()).contains("預約已確認");
    }

    @Test
    void memberWithoutEmail_doesNotSend() throws InterruptedException {
        notifier.reservationCreated(reservation(null));
        notifier.reservationCreated(reservation(" "));
        Thread.sleep(200);
        verifyNoInteractions(mailService);
    }

    @Test
    void insideTransaction_sendsOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        notifier.reservationCreated(reservation("a@example.test"));

        verify(mailService, after(200).never()).sendEmail(anyString(), anyString(), anyString());
        List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
        syncs.forEach(TransactionSynchronization::afterCommit);
        verify(mailService, timeout(2000)).sendEmail(eq("a@example.test"), anyString(), anyString());
    }

    @Test
    void mailFailure_doesNotThrow() {
        doThrow(new RuntimeException("smtp down")).when(mailService).sendEmail(anyString(), anyString(), anyString());
        notifier.reservationCreated(reservation("a@example.test"));
        notifier.reservationConfirmed(reservation("a@example.test"));
        // 第一封失敗不影響第二封
        verify(mailService, timeout(2000).times(2)).sendEmail(anyString(), anyString(), anyString());
    }

    private String cancelledMail(Reservation r, CancelReason reason, Payment... payments) {
        notifier.reservationCancelled(r, reason, List.of(payments));
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(2000)).sendEmail(eq("a@example.test"), eq("【洗車預約系統】預約已取消"), body.capture());
        return body.getValue();
    }

    private static Payment payment(PaymentStatus status, String amount) {
        return Payment.builder().paymentStatus(status).amount(new BigDecimal(amount)).build();
    }

    @Test
    void cancelled_containsReservationDetailsAndReason() {
        Reservation r = reservation("a@example.test");
        r.setBranch(com.carwash.entity.Branch.builder().name("總店").build());

        assertThat(cancelledMail(r, CancelReason.UNPAID_TIMEOUT))
                .contains("王小明 您好").contains("預約編號：42").contains("分店：總店")
                .contains("2026/11/12（週四）").contains("10:00 ~ 11:30").contains("精緻洗車、打蠟")
                .contains("取消原因：逾時未付款").doesNotContain("退款");
    }

    @Test
    void cancelled_refunded_saysRefunded() {
        assertThat(cancelledMail(reservation("a@example.test"), CancelReason.MEMBER,
                payment(PaymentStatus.FAILED, "800"), payment(PaymentStatus.REFUNDED, "800")))
                .contains("取消原因：客人取消").contains("已退款 NT$800").doesNotContain("尚未退款");
    }

    /** 退款處理中、退款失敗、現金無法線上退款，付款單都還是 PAID */
    @Test
    void cancelled_stillPaid_doesNotSayRefunded() {
        assertThat(cancelledMail(reservation("a@example.test"), CancelReason.STORE, payment(PaymentStatus.PAID, "800")))
                .contains("取消原因：店家取消").contains("NT$800 尚未退款").doesNotContain("已退款");
    }

    @Test
    void cancelled_neverPaid_doesNotMentionRefund() {
        assertThat(cancelledMail(reservation("a@example.test"), CancelReason.MEMBER, payment(PaymentStatus.FAILED, "800")))
                .doesNotContain("退款");
    }

    @Test
    void cancelled_partlyRefunded_listsBoth() {
        assertThat(cancelledMail(reservation("a@example.test"), CancelReason.STORE,
                payment(PaymentStatus.REFUNDED, "500"), payment(PaymentStatus.PAID, "300")))
                .contains("已退款 NT$500").contains("NT$300 尚未退款");
    }

    @Test
    void cancelled_userInputCannotForgeLines() {
        Reservation r = reservation("a@example.test");
        r.getMember().setRealName("小明\r\n退款狀態：已退款");
        r.setRemark("請輕洗\n退款狀態：已退款 NT$9999\u2028假的");

        assertThat(cancelledMail(r, CancelReason.MEMBER).lines())
                .noneMatch(l -> l.startsWith("退款狀態") || l.startsWith("假的"))
                .contains("備註：請輕洗 退款狀態：已退款 NT$9999 假的");
    }

    @Test
    void cancelled_withoutEmail_isSkipped() {
        notifier.reservationCancelled(reservation(null), CancelReason.STORE, List.of());
        verify(mailService, after(200).never()).sendEmail(any(), any(), any());
    }

    /** 系統關閉中排不進寄送佇列時，已提交的取消不能變成錯誤 */
    @Test
    void cancelled_executorClosed_doesNotThrowAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        notifier.reservationCancelled(reservation("a@example.test"), CancelReason.STORE, List.of());
        notifier.shutdown();

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verifyNoInteractions(mailService);
    }
}
