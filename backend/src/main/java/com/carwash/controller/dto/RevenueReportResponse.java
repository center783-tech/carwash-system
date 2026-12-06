package com.carwash.controller.dto;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.ReportPeriod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 營收報表。營收一律以「已付款（PAID）付款單所屬預約的服務日期」認列（提早預付也算在服務當天）；
 * 已退款的付款單不計入營收，另外列在 refundAmount。
 *
 * @param endDate 區間最後一天（含）
 */
public record RevenueReportResponse(
        ReportPeriod period,
        LocalDate startDate,
        LocalDate endDate,
        Summary summary,
        ReservationStats reservations,
        List<TrendPoint> trend,
        List<MethodItem> byMethod,
        List<ServiceItemRow> byService,
        List<SourceItem> bySource,
        List<DetailRow> details) {

    /**
     * @param growthRate 與上一個同長度區間比較的成長百分比；上一期為 0 時為 null
     */
    public record Summary(
            BigDecimal revenue,
            long paymentCount,
            BigDecimal averageOrderValue,
            BigDecimal refundAmount,
            long refundCount,
            BigDecimal previousRevenue,
            BigDecimal growthRate) {
    }

    /** 以預約日期落在區間內的預約統計 */
    public record ReservationStats(long total, long completed, long cancelled) {
    }

    public record TrendPoint(String label, BigDecimal revenue, long count) {
    }

    public record MethodItem(PaymentMethod method, BigDecimal revenue, long count) {
    }

    public record ServiceItemRow(String name, BigDecimal revenue, long count) {
    }

    /** source：RESERVATION（線上預約）或 WALK_IN（現場訂單） */
    public record SourceItem(String source, BigDecimal revenue, long count) {
    }

    /**
     * 營收明細（匯出 Excel 用），一筆付款單或一張現場訂單一列，依服務時間排序。
     *
     * @param orderNo        預約：星期字母＋當天流水號（與後台預約管理相同，例如 A001）；現場訂單：W＋編號
     * @param paymentStatus  PAID 或 REFUNDED；REFUNDED 不計入營收
     * @param originalAmount 折扣前金額；預約依服務目前價格推算，只有用優惠券時才會和實收不同
     * @param tradeNo        藍新金流的商店訂單編號，對帳用；現金等沒有
     */
    public record DetailRow(
            String orderNo,
            String source,
            LocalDate serviceDate,
            LocalTime serviceTime,
            String customerName,
            String phone,
            String plateNumber,
            String services,
            String employeeName,
            BigDecimal originalAmount,
            BigDecimal discountAmount,
            BigDecimal amount,
            PaymentMethod method,
            String paymentStatus,
            LocalDateTime paidAt,
            String couponCode,
            String tradeNo,
            String remark,
            String branchName) {
    }
}
