package com.carwash.entity;

import com.carwash.constant.CancelReason;
import com.carwash.constant.ReservationStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@EntityListeners(com.carwash.realtime.StaffChangeListener.class)
@Table(name = "reservations", indexes = {
        @Index(name = "idx_res_date_time", columnList = "reservation_date, time_slot_start")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reservation {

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

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", nullable = false)
    private ServiceItem serviceItem;

    /** 這筆預約選的全部服務（含主要服務）；舊資料由 V028 補齊 */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "reservation_services",
            joinColumns = @JoinColumn(name = "reservation_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    @OrderBy("id")
    @Builder.Default
    private List<ServiceItem> services = new ArrayList<>();

    /** 可為 NULL，後台再指派 */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    /** 預約的車位區；舊資料沒有車位區所以可為 NULL，新預約一律必填 */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id")
    private ParkingZone zone;

    @Column(name = "reservation_date", nullable = false)
    private LocalDate reservationDate;

    @Column(name = "time_slot_start", nullable = false)
    private LocalTime timeSlotStart;

    @Column(name = "time_slot_end", nullable = false)
    private LocalTime timeSlotEnd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ReservationStatus status = ReservationStatus.PENDING;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    /** 使用的優惠券，可為 NULL */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "coupon_id")
    private Coupon coupon;

    @Column(length = 255)
    private String remark;

    /** 全部服務；舊資料或測試沒有關聯時退回主要服務 */
    public List<ServiceItem> allServices() {
        return services == null || services.isEmpty() ? List.of(serviceItem) : services;
    }

    /** 服務名稱，以「、」串接 */
    public String serviceNames() {
        return allServices().stream().map(ServiceItem::getName).collect(java.util.stream.Collectors.joining("、"));
    }

    /** 取消時間；未取消，或取消紀錄功能（V041）上線前取消的為 null。以下取消欄位只在取消當下寫入一次 */
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_source", length = 20)
    private CancelReason cancelSource;

    /** 店家取消時登入的後台帳號；和員工一樣只存 id 與當下的名稱、不建關聯，對方之後被刪除也讀得到 */
    @Column(name = "cancelled_by_admin_id")
    private Long cancelledByAdminId;

    @Column(name = "cancelled_by_account_name", length = 50)
    private String cancelledByAccountName;

    /** 店家取消時平板選的操作人；網頁取消為 null */
    @Column(name = "cancelled_by_employee_id")
    private Long cancelledByEmployeeId;

    @Column(name = "cancelled_by_employee_name", length = 50)
    private String cancelledByEmployeeName;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Payment> payments = new ArrayList<>();
}
