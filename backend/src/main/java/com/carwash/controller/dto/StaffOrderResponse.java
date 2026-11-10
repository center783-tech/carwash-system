package com.carwash.controller.dto;

import com.carwash.entity.Member;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.WalkInOrder;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/** 現場操作台的訂單；source 目前固定為 WALK_IN */
public record StaffOrderResponse(
        Long id,
        LocalTime time,
        String plateNumber,
        String source,
        List<Long> serviceIds,
        String serviceName,
        Long employeeId,
        String employeeName,
        String status,
        BigDecimal amount,
        boolean paid,
        LocalTime estimatedEndTime,
        Long zoneId,
        String zoneName,
        Long memberId,
        String memberName,
        String clientRequestId) {

    public static StaffOrderResponse from(WalkInOrder o) {
        Member m = o.getMember();
        return new StaffOrderResponse(
                o.getId(),
                o.getOrderTime(),
                o.getPlateNumber(),
                "WALK_IN",
                o.getServices().stream().map(ServiceItem::getId).toList(),
                o.serviceNames(),
                o.getEmployee() != null ? o.getEmployee().getId() : null,
                o.getEmployee() != null ? o.getEmployee().getName() : null,
                o.getStatus().name(),
                o.payable(),
                o.getPaidAt() != null,
                o.getEstimatedEndTime(),
                o.getZone() != null ? o.getZone().getId() : null,
                o.getZone() != null ? o.getZone().getName() : null,
                m != null ? m.getId() : null,
                m != null ? CustomerLookupResponse.displayName(m) : null,
                o.getClientRequestId());
    }
}
