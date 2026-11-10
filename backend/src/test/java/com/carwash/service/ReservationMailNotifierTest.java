package com.carwash.service;

import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Member;
import com.carwash.entity.ParkingZone;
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
}
