package com.carwash.controller.dto;

import com.carwash.constant.CancelReason;
import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@AllArgsConstructor
public class ReservationResponse {

    private Long id;
    private Long memberId;
    private String memberName;
    private Long vehicleId;
    private String plateNumber;
    private Long serviceId;
    /** 全部服務名稱，以「、」串接 */
    private String serviceName;
    private java.util.List<Long> serviceIds;
    private Long employeeId;
    private String employeeName;
    private String zoneName;
    private LocalDate reservationDate;
    private LocalTime timeSlotStart;
    private LocalTime timeSlotEnd;
    private ReservationStatus status;
    private BigDecimal totalAmount;
    private String couponCode;
    private String remark;
    private LocalDateTime createdAt;
    /** 付款狀態：PAID 已付款、REFUNDED 已退款、其餘（含尚未建立付款單）為 UNPAID */
    private PaymentStatus paymentStatus;
    /** 已付款時的付款方式；未付款但選了現場付現為 CASH，其餘為 NULL */
    private PaymentMethod paymentMethod;
    /** 店家在洗車前照片的留言；只有「我的預約」列表會填 */
    private String staffMessage;
    /** 是否有洗車前照片；只有「我的預約」列表會填 */
    private boolean hasPhotos;
    /** 這筆預約是否已評價；只有「我的預約」列表與單筆查詢會填 */
    private boolean reviewed;
    private Long branchId;
    private String branchName;
    /** 預約編號（星期字母＋當天流水號，和後台一致）；只有「我的預約」列表會填 */
    private String orderNo;
    /** 是否已超過會員自行取消的期限（以伺服器時間判斷，不看預約狀態）；只有「我的預約」列表與單筆查詢會填 */
    private Boolean selfCancelClosed;
    /** 會員自行取消的期限：開始前幾小時 */
    private int selfCancelHours;
    /** 已付款、取消時系統會自動線上退款的金額 */
    private BigDecimal autoRefundAmount;
    /** 已付款、但取消時要由店家自行退款的金額（現金等） */
    private BigDecimal manualRefundAmount;
    /** 取消紀錄；只給後台看，會員的回應一律為 null（見 {@link #forStaff}）。沒有資料也是 null */
    private LocalDateTime cancelledAt;
    private CancelReason cancelSource;
    /** 店家取消時登入的後台帳號 */
    private String cancelledByAccountName;
    /** 店家取消時平板選的操作人；網頁取消為 null */
    private String cancelledByEmployeeName;

    /** 後台用：多了取消紀錄 */
    public static ReservationResponse forStaff(Reservation r) {
        ReservationResponse response = from(r);
        response.setCancelledAt(r.getCancelledAt());
        response.setCancelSource(r.getCancelSource());
        response.setCancelledByAccountName(r.getCancelledByAccountName());
        response.setCancelledByEmployeeName(r.getCancelledByEmployeeName());
        return response;
    }

    /** 會員也能看的內容，不含取消紀錄 */
    public static ReservationResponse from(Reservation r) {
        return new ReservationResponse(
                r.getId(),
                r.getMember().getId(),
                r.getMember().getRealName() != null ? r.getMember().getRealName() : r.getMember().getUsername(),
                r.getVehicle().getId(),
                r.getVehicle().getPlateNumber(),
                r.getServiceItem().getId(),
                r.serviceNames(),
                r.allServices().stream().map(com.carwash.entity.ServiceItem::getId).toList(),
                r.getEmployee() != null ? r.getEmployee().getId() : null,
                r.getEmployee() != null ? r.getEmployee().getName() : null,
                r.getZone() != null ? r.getZone().getName() : null,
                r.getReservationDate(),
                r.getTimeSlotStart(),
                r.getTimeSlotEnd(),
                r.getStatus(),
                r.getTotalAmount(),
                r.getCoupon() != null ? r.getCoupon().getCode() : null,
                r.getRemark(),
                r.getCreatedAt(),
                summarizePaymentStatus(r),
                paidMethod(r),
                null,
                false,
                false,
                r.getBranchId(),
                r.getBranch() != null ? r.getBranch().getName() : null,
                null,
                null,
                SelfCancelPolicy.HOURS,
                paidAmount(r, true),
                paidAmount(r, false),
                null,
                null,
                null,
                null
        );
    }

    private static BigDecimal paidAmount(Reservation r, boolean onlineRefund) {
        return r.getPayments().stream()
                .filter(p -> p.getPaymentStatus() == PaymentStatus.PAID && p.supportsOnlineRefund() == onlineRefund)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static PaymentStatus summarizePaymentStatus(Reservation r) {
        boolean refunded = false;
        for (Payment p : r.getPayments()) {
            if (p.getPaymentStatus() == PaymentStatus.PAID) {
                return PaymentStatus.PAID;
            }
            refunded |= p.getPaymentStatus() == PaymentStatus.REFUNDED;
        }
        return refunded ? PaymentStatus.REFUNDED : PaymentStatus.UNPAID;
    }

    /** 已付款 → 實際付款方式；未付款但選了現場付現 → CASH；其餘 NULL */
    private static PaymentMethod paidMethod(Reservation r) {
        return r.getPayments().stream()
                .filter(p -> p.getPaymentStatus() == PaymentStatus.PAID)
                .map(Payment::getPaymentMethod)
                .findFirst()
                .orElseGet(() -> r.getPayments().stream()
                        .filter(p -> p.getPaymentStatus() == PaymentStatus.UNPAID && p.getPaymentMethod() == PaymentMethod.CASH)
                        .map(Payment::getPaymentMethod)
                        .findFirst().orElse(null));
    }
}
