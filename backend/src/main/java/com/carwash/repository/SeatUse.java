package com.carwash.repository;

import java.time.LocalTime;

/** 某車位區被一筆預約或現場單佔用的時間；算整天的剩餘車位時一次查出來，不用每個時段各查一次 */
public record SeatUse(Long zoneId, LocalTime start, LocalTime end) {

    /** 和 [from, to) 是否重疊；剛好接續不算。沒有時間的資料不佔位（和 countOverlapping 的 SQL 判斷相同） */
    public boolean overlaps(LocalTime from, LocalTime to) {
        return start != null && end != null && start.isBefore(to) && end.isAfter(from);
    }
}
