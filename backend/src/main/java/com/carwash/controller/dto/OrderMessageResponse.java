package com.carwash.controller.dto;

import com.carwash.entity.OrderMessage;

import java.time.LocalDateTime;

/** 店家留言；沒有留言時 message 為 null */
public record OrderMessageResponse(String message, LocalDateTime updatedAt) {

    public static final OrderMessageResponse EMPTY = new OrderMessageResponse(null, null);

    public static OrderMessageResponse from(OrderMessage m) {
        return m == null ? EMPTY : new OrderMessageResponse(m.getMessage(), m.getUpdatedAt());
    }
}
