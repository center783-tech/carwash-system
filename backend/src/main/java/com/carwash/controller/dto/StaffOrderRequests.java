package com.carwash.controller.dto;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** 現場操作台 /api/staff/orders 的請求格式 */
public final class StaffOrderRequests {

    private StaffOrderRequests() {
    }

    public record Create(
            @NotBlank(message = "車牌不可為空") @Size(max = 20, message = "車牌過長") String plateNumber,
            @Size(max = 20, message = "電話過長") String phone,
            @NotEmpty(message = "請選擇服務項目") List<Long> serviceIds,
            Long employeeId,
            @DecimalMin(value = "0", message = "折扣不可為負數") BigDecimal discountAmount,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId) {
    }

    public record Update(
            @NotBlank(message = "車牌不可為空") @Size(max = 20, message = "車牌過長") String plateNumber,
            @NotEmpty(message = "請選擇服務項目") List<Long> serviceIds,
            Long employeeId,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId) {
    }

    public record ChangeStatus(
            @NotNull(message = "缺少狀態") WalkInOrderStatus status,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId) {
    }

    public record Pay(
            @NotNull(message = "請選擇收款方式") PaymentMethod method,
            @NotNull(message = "缺少金額") BigDecimal amount,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId) {
    }

    public record Delete(@NotNull(message = "缺少操作人") Long operatedByEmployeeId) {
    }
}
