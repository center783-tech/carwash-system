package com.carwash.entity;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** 現場操作台建立的訂單（不經預約流程）。 */
@Entity
@EntityListeners(com.carwash.realtime.StaffChangeListener.class)
@Table(name = "walk_in_orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalkInOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所屬分店（預設 1 = 總店） */
    @Column(name = "branch_id", nullable = false)
    @Builder.Default
    private Long branchId = 1L;

    /** 所屬分店（唯讀關聯，只用來顯示分店名稱；寫入一律用 branchId） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", insertable = false, updatable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Branch branch;

    /** 樂觀鎖：兩個人同時修改同一筆時，後存的會失敗（GlobalExceptionHandler 回「資料已被其他人修改」），不會默默蓋掉 */
    @Version
    private Long version;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Column(length = 20)
    private String phone;

    /** 依車牌／電話對應到的會員；現場客人不用註冊，對不到就是 null */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;

    /** 可複選的服務項目；原價為各項目價格加總 */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "walk_in_order_services",
            joinColumns = @JoinColumn(name = "order_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    @OrderBy("id")
    @Builder.Default
    private List<ServiceItem> services = new ArrayList<>();

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    /** 佔用的停車區；完成（車開走）前都算佔用一個車位，和線上預約共用名額 */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id")
    private ParkingZone zone;

    /** 現場操作台上選擇的操作人 */
    @Column(name = "operated_by_employee_id")
    private Long operatedByEmployeeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private WalkInOrderStatus status = WalkInOrderStatus.CHECKED_IN;

    @Column(name = "original_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal originalAmount;

    @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    /** 實收金額；尚未收款為 NULL */
    @Column(name = "paid_amount", precision = 10, scale = 2)
    private BigDecimal paidAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30)
    private PaymentMethod paymentMethod;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "order_time", nullable = false)
    private LocalTime orderTime;

    /** 預估完成時間 = 下單時間 + 各服務時長加總（不超過當天 23:59:59） */
    @Column(name = "estimated_end_time", nullable = false)
    private LocalTime estimatedEndTime;

    /** 平板產生的單號；離線暫存後重送時用來避免重複建單 */
    @Column(name = "client_request_id", length = 64, unique = true)
    private String clientRequestId;

    @Column(nullable = false)
    @Builder.Default
    private boolean deleted = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /** 服務項目名稱，以「、」串接 */
    public String serviceNames() {
        return services.stream().map(ServiceItem::getName).collect(java.util.stream.Collectors.joining("、"));
    }

    /** 應收金額 = 原價 − 折扣，不小於 0 */
    public BigDecimal payable() {
        BigDecimal v = originalAmount.subtract(discountAmount);
        return v.signum() < 0 ? BigDecimal.ZERO : v;
    }
}
