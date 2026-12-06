package com.carwash.controller.dto;

import com.carwash.entity.WalkInOrder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** 後台現場訂單列表；比操作台用的 StaffOrderResponse 多了金額明細與操作人 */
public record WalkInOrderAdminResponse(
        Long id,
        LocalDate orderDate,
        LocalTime orderTime,
        String plateNumber,
        String phone,
        String serviceName,
        String employeeName,
        String operatorName,
        String status,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal payableAmount,
        BigDecimal paidAmount,
        String paymentMethod,
        LocalDateTime paidAt,
        /** 對應到的會員；沒有為 null */
        Long memberId,
        Long branchId,
        String branchName) {

    public static WalkInOrderAdminResponse from(WalkInOrder o, String operatorName) {
        return new WalkInOrderAdminResponse(
                o.getId(),
                o.getOrderDate(),
                o.getOrderTime(),
                o.getPlateNumber(),
                o.getPhone(),
                o.serviceNames(),
                o.getEmployee() != null ? o.getEmployee().getName() : null,
                operatorName,
                o.getStatus().name(),
                o.getOriginalAmount(),
                o.getDiscountAmount(),
                o.payable(),
                o.getPaidAmount(),
                o.getPaymentMethod() != null ? o.getPaymentMethod().name() : null,
                o.getPaidAt(),
                o.getMember() != null ? o.getMember().getId() : null,
                o.getBranchId(),
                o.getBranch() != null ? o.getBranch().getName() : null);
    }
}
