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
@Table(name = "walk_in_orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalkInOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Column(length = 20)
    private String phone;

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
