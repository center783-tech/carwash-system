package com.carwash.constant;

public final class NotifyStatus {

    // 已收到藍新 NotifyURL 通知，但尚未完成驗證與狀態更新。
    public static final String RECEIVED = "RECEIVED";

    // 已完成驗證、解密與訂單/付款狀態更新。
    public static final String PROCESSED = "PROCESSED";

    // 通知格式不正確、驗證失敗、找不到付款資料或處理過程發生錯誤。
    public static final String FAILED = "FAILED";

    // 重複通知或業務上不需要處理的通知。
    public static final String IGNORED = "IGNORED";

    // 驗證失敗或格式不正確的通知。
    public static final String INVALID = "INVALID";

    // 系統自動退款的紀錄（見 AutoRefundService）：已收款、退款尚未完成。
    public static final String REFUND_PENDING = "REFUND_PENDING";

    // 系統自動退款成功。
    public static final String REFUNDED = "REFUNDED";

    // 系統自動退款失敗，需要人工到金流後台確認並退款。
    public static final String REFUND_FAILED = "REFUND_FAILED";

    private NotifyStatus() {
    }
}
