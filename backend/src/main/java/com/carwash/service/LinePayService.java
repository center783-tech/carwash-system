package com.carwash.service;

import com.carwash.controller.dto.LinePayRequestResponse;
import com.carwash.controller.dto.LinePayStatusResponse;
import com.carwash.entity.Payment;

public interface LinePayService {

    /** 為預約建立 LINE Pay 付款單並呼叫 Request API，回傳付款頁網址 */
    LinePayRequestResponse requestPayment(Long reservationId, Long memberId);

    /**
     * 使用者授權後被導回 confirmUrl 時呼叫：驗證 orderId 與 transactionId 相符後呼叫 Confirm API 完成扣款。
     * 回傳 true 表示付款成功（重複呼叫已付款的單也回 true）；扣款後發現預約已取消或重複付款而退款時回 false。
     */
    boolean confirm(String transactionId, String orderId);

    /** 使用者在 LINE Pay 頁面取消付款：仍未付款的付款單標記為 FAILED */
    void cancel(String orderId);

    /** 向 LINE Pay 查詢付款狀態並同步（confirmUrl 沒被呼叫到時的備援，例如使用者授權後直接關掉頁面） */
    LinePayStatusResponse queryPaymentStatus(Long paymentId, Long memberId);

    /**
     * 逾時取消前呼叫：向 LINE Pay 查詢並同步付款單，只有明確沒付款才回 true（已授權未扣款的會補扣款並回 false）。
     * 已付款或結果不明回 false；連不上會丟例外。兩種情況都不可以當成未付款。
     */
    boolean confirmUnpaid(Long paymentId);

    /** 全額退款（取消預約時用）；失敗會丟 BusinessException */
    void refund(Payment payment);
}
