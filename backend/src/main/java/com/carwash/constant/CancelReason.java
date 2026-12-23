package com.carwash.constant;

/** 預約取消的原因，寫在取消通知信裡，也存進 reservations.cancel_source（名稱不可改） */
public enum CancelReason {
    MEMBER("客人取消"),
    STORE("店家取消"),
    UNPAID_TIMEOUT("逾時未付款");

    private final String label;

    CancelReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
