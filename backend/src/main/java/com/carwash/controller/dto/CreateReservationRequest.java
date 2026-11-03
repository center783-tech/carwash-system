package com.carwash.controller.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
public class CreateReservationRequest {

    /** 會員預約時會被忽略（一律以登入者為準）；後台代客預約時必填 */
    private Long memberId;

    @NotNull
    private Long vehicleId;

    /** 要預約的服務（可多項，第一個為主要服務）；舊版只送 serviceId 也接受 */
    private java.util.List<Long> serviceIds;

    /** 舊版相容：只選一項時可用 */
    private Long serviceId;

    public java.util.List<Long> resolveServiceIds() {
        if (serviceIds != null && !serviceIds.isEmpty()) {
            return serviceIds;
        }
        return serviceId != null ? java.util.List.of(serviceId) : java.util.List.of();
    }

    /** 可為 null，後台再指派員工 */
    private Long employeeId;

    @NotNull(message = "請選擇車位區")
    private Long zoneId;

    @NotNull
    private LocalDate reservationDate;

    @NotNull
    private LocalTime timeSlotStart;

    /** member_coupons.id，可為 null */
    private Long couponId;

    private String remark;
}
