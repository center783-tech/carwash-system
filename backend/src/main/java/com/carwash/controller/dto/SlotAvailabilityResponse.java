package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 指定日期下，某個開始時段所有啟用車位區加總的剩餘車位 */
@Data
@AllArgsConstructor
public class SlotAvailabilityResponse {

    /** 開始時間，格式 HH:mm */
    private String time;
    private Integer available;
}
