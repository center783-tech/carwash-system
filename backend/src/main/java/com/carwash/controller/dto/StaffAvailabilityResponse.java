package com.carwash.controller.dto;

import java.time.LocalTime;
import java.util.List;

/**
 * 現場開單前查詢：從現在開始做所選服務，到 end 為止各停車區還剩幾個車位（已扣掉線上預約與進行中的現場單），
 * 以及這段時間有預約或現場單在身的員工。
 */
public record StaffAvailabilityResponse(
        LocalTime start,
        LocalTime end,
        List<ZoneAvailabilityResponse> zones,
        List<Long> busyEmployeeIds) {
}
