package com.carwash.constant;

import com.carwash.entity.Reservation;

import java.time.LocalDateTime;

/**
 * 會員自行取消預約的期限：開始前 HOURS 小時以上（含剛好）才可以；後台取消與逾時未付款自動取消不受限。
 * 時數只在這裡設定，錯誤訊息、信件與前端畫面（經由 API 回傳）都由此帶出。
 * 和 UnpaidReservationScheduler 的「建立後 2 小時未付款自動取消」是不同規則，數字相同只是巧合，不要共用。
 */
public final class SelfCancelPolicy {

    public static final int HOURS = 2;

    private SelfCancelPolicy() {
    }

    /** 已超過會員自行取消的期限（不到 HOURS 小時，或已經開始） */
    public static boolean isClosed(Reservation reservation, LocalDateTime now) {
        return now.isAfter(startOf(reservation).minusHours(HOURS));
    }

    /** 會員現在不能取消的原因；可以取消時回傳 null */
    public static String rejectReason(Reservation reservation, LocalDateTime now) {
        if (reservation.getStatus() == ReservationStatus.IN_PROGRESS || !now.isBefore(startOf(reservation))) {
            return "預約已開始，無法自行取消，請聯絡店家協助";
        }
        return isClosed(reservation, now)
                ? "預約開始前 " + HOURS + " 小時內無法自行取消，請聯絡店家協助"
                : null;
    }

    private static LocalDateTime startOf(Reservation reservation) {
        return LocalDateTime.of(reservation.getReservationDate(), reservation.getTimeSlotStart());
    }
}
