package com.carwash.entity;

import com.carwash.constant.PhotoCategory;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** 洗車前照片；reservationId 與 walkInOrderId 只會有一個有值 */
@Entity
@Table(name = "order_photos")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderPhoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "walk_in_order_id")
    private Long walkInOrderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PhotoCategory category;

    /** FileStorageService.uploadOrderPhoto() 回傳的網址 */
    @Column(nullable = false, length = 500)
    private String url;

    /** 平板上傳時的操作人；後台網頁上傳為 null */
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
