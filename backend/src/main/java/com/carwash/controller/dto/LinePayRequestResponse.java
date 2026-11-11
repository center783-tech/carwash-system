package com.carwash.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 建立 LINE Pay 付款後回給前端：把瀏覽器導到 paymentUrl 即可進入 LINE Pay 付款頁 */
@Getter
@AllArgsConstructor
public class LinePayRequestResponse {

    private final Long paymentId;
    private final String orderId;
    /** LINE Pay 交易序號（19 位數，用字串避免前端 JavaScript 數字精度問題） */
    private final String transactionId;
    /** 電腦／手機瀏覽器用的付款頁網址（20 分鐘內有效） */
    private final String paymentUrl;
    /** 手機上直接開 LINE App 付款的網址 */
    private final String appPaymentUrl;
}
