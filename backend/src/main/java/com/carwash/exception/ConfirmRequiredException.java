package com.carwash.exception;

/**
 * 需要現場人員確認才能繼續的狀況（例如車位已滿、員工正在忙）。
 * 回傳 HTTP 409，平板會跳出確認視窗，按「仍要建立」時帶 force=true 重送。
 */
public class ConfirmRequiredException extends BusinessException {

    public ConfirmRequiredException(String message) {
        super(message);
    }
}
