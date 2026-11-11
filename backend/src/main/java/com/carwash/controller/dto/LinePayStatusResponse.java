package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 查詢／同步 LINE Pay 付款結果 */
@Getter
@AllArgsConstructor
public class LinePayStatusResponse {

    private final Long paymentId;
    private final String orderId;
    private final String transactionId;
    /** 我們的付款單狀態（UNPAID / PAID / FAILED / REFUNDED） */
    private final String paymentStatus;
    /** 預約狀態 */
    private final String orderStatus;
    /** LINE Pay 回傳的 returnCode */
    private final String returnCode;
    private final String message;
}
