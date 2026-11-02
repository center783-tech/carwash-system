package com.carwash.constant;

import java.time.LocalTime;

/** 營業班別：上午班、下午班預設營業，晚班預設不營業（後台可依日期調整） */
public enum ShiftPeriod {
    MORNING(LocalTime.of(8, 0), LocalTime.of(12, 0), true),
    AFTERNOON(LocalTime.of(13, 0), LocalTime.of(17, 0), true),
    EVENING(LocalTime.of(19, 0), LocalTime.of(22, 0), false);

    private final LocalTime start;
    private final LocalTime end;
    private final boolean defaultOpen;

    ShiftPeriod(LocalTime start, LocalTime end, boolean defaultOpen) {
        this.start = start;
        this.end = end;
        this.defaultOpen = defaultOpen;
    }

    public LocalTime start() {
        return start;
    }

    public LocalTime end() {
        return end;
    }

    public boolean defaultOpen() {
        return defaultOpen;
    }
}
