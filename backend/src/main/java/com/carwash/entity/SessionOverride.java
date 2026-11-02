package com.carwash.entity;

import com.carwash.constant.ShiftPeriod;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 班別設定：某天的某個班別和預設不同（上午班/下午班休息，或晚班加開） */
@Entity
@Table(name = "session_overrides")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "override_date", nullable = false)
    private LocalDate overrideDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ShiftPeriod period;

    /** true = 這個班別當天營業；false = 當天休息 */
    @Column(name = "is_open", nullable = false)
    private Boolean open;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
