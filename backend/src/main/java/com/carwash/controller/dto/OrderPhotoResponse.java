package com.carwash.controller.dto;

import com.carwash.entity.OrderPhoto;

import java.time.LocalDateTime;

public record OrderPhotoResponse(
        Long id,
        String category,
        String categoryLabel,
        String url,
        String employeeName,
        LocalDateTime createdAt) {

    public static OrderPhotoResponse from(OrderPhoto p) {
        return new OrderPhotoResponse(
                p.getId(),
                p.getCategory().name(),
                p.getCategory().getLabel(),
                p.getUrl(),
                p.getEmployee() != null ? p.getEmployee().getName() : null,
                p.getCreatedAt());
    }
}
