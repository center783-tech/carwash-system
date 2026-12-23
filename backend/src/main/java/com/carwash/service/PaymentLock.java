package com.carwash.service;

import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * 「取消預約」與「付款成功」互斥用的鎖（鎖預約那一列），避免兩邊同時進行時互相蓋掉狀態，或重複通知觸發兩次退款。
 *
 * 交易一定要用 READ COMMITTED：MySQL 預設的 REPEATABLE READ 會讀到交易開始時的舊快照，
 * 等到鎖之後仍看不到對方剛寫入的「已付款／已退款」，鎖了等於沒鎖。
 */
@Component
public class PaymentLock {

    @PersistenceContext
    private EntityManager em;

    /** 開新交易並鎖住付款單所屬的預約，再執行 action（參數：最新的付款單、同預約的全部付款單）；不可以在別的交易內呼叫 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public <T> T callLocked(Long paymentId, BiFunction<Payment, List<Payment>, T> action) {
        Payment payment = em.find(Payment.class, paymentId);
        if (payment == null) {
            throw ResourceNotFoundException.of("Payment", paymentId);
        }
        return action.apply(payment, lock(payment.getReservation()));
    }

    /**
     * 鎖住預約並從資料庫重讀預約與它的全部付款單（同一個 session 裡可能留有舊資料），回傳最新的付款單。
     * 必須在 READ COMMITTED 交易內、修改這些物件之前呼叫。
     */
    public List<Payment> lock(Reservation reservation) {
        if (!Objects.equals(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel(),
                TransactionDefinition.ISOLATION_READ_COMMITTED)) {
            throw new IllegalStateException("PaymentLock 必須在 READ COMMITTED 交易內使用");
        }
        em.refresh(reservation, LockModeType.PESSIMISTIC_WRITE);
        List<Payment> payments = em.createQuery(
                        "select p from Payment p where p.reservation.id = :id order by p.id", Payment.class)
                .setParameter("id", reservation.getId())
                .getResultList();
        payments.forEach(em::refresh);
        return payments;
    }
}
