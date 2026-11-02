package com.carwash.constant;

import java.time.LocalTime;
import java.util.Map;

/** 可預約時段的判斷：服務必須整段落在「當天有營業的某一個班別」內，不能跨午休或超過下班 */
public final class BusinessHours {

    public static final int SLOT_STEP_MINUTES = 30;

    private BusinessHours() {
    }

    /** 第一個班別的上班時間（時段列表由此開始） */
    public static LocalTime firstStart() {
        return ShiftPeriod.MORNING.start();
    }

    /** 最後一個班別的下班時間（時段列表到此為止） */
    public static LocalTime lastEnd() {
        return ShiftPeriod.EVENING.end();
    }

    /** 該班別當天是否營業：後台有設定就依設定，沒設定就用預設 */
    public static boolean isOpen(Map<ShiftPeriod, Boolean> overrides, ShiftPeriod period) {
        return overrides.getOrDefault(period, period.defaultOpen());
    }

    /** 從 start 開始做 durationMinutes 分鐘的服務，能否在某個營業中的班別內完成 */
    public static boolean fits(Map<ShiftPeriod, Boolean> overrides, LocalTime start, int durationMinutes) {
        LocalTime end = start.plusMinutes(durationMinutes);
        // plusMinutes 跨午夜會繞回，end 比 start 早就代表超過營業時間
        if (end.isBefore(start)) return false;
        for (ShiftPeriod p : ShiftPeriod.values()) {
            if (isOpen(overrides, p) && !start.isBefore(p.start()) && !end.isAfter(p.end())) {
                return true;
            }
        }
        return false;
    }
}
