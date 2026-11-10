package com.carwash.controller.dto;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 現場操作台 /api/staff/orders 的請求格式 */
public final class StaffOrderRequests {

    private StaffOrderRequests() {
    }

    /**
     * 建立現場訂單。
     * zoneId 不帶時自動挑還有空位的停車區；memberId 不帶時依車牌／電話自動對應會員。
     * 車位已滿或員工正在忙時回 409，現場確認後帶 force=true 重送。
     * clientRequestId 是平板產生的單號，同一個單號重送只會建立一次（離線暫存補送用）；
     * orderedAt 是離線時實際開單的時間，只接受 24 小時內。
     */
    public record Create(
            @NotBlank(message = "車牌不可為空") @Size(max = 20, message = "車牌過長") String plateNumber,
            @Size(max = 20, message = "電話過長") String phone,
            @NotEmpty(message = "請選擇服務項目") List<Long> serviceIds,
            Long employeeId,
            @DecimalMin(value = "0", message = "折扣不可為負數") BigDecimal discountAmount,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId,
            Long zoneId,
            Long memberId,
            Boolean force,
            @Size(max = 64, message = "單號過長") String clientRequestId,
            LocalDateTime orderedAt) {

        /** 舊版平板只送前六個欄位 */
        public Create(String plateNumber, String phone, List<Long> serviceIds, Long employeeId,
                      BigDecimal discountAmount, Long operatedByEmployeeId) {
            this(plateNumber, phone, serviceIds, employeeId, discountAmount, operatedByEmployeeId,
                    null, null, null, null, null);
        }

        public boolean forced() {
            return Boolean.TRUE.equals(force);
        }
    }

    public record Update(
            @NotBlank(message = "車牌不可為空") @Size(max = 20, message = "車牌過長") String plateNumber,
            @NotEmpty(message = "請選擇服務項目") List<Long> serviceIds,
            Long employeeId,
            @NotNull(message = "缺少操作人") Long operatedByEmployeeId,
            Boolean force) {

        public Update(String plateNumber, List<Long> serviceIds, Long employeeId, Long operatedByEmployeeId) {
            this(plateNumber, serviceIds, employeeId, operatedByEmployeeId, null);
        }

        public boolean forced() {
            return Boolean.TRUE.equals(force);
        }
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
