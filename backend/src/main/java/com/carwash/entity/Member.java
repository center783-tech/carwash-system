package com.carwash.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "members")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所屬分店（預設 1 = 總店） */
    @Column(name = "branch_id", nullable = false)
    @Builder.Default
    private Long branchId = 1L;

    @Column(nullable = false, length = 50)
    private String username;

    @ToString.Exclude
    @Column(nullable = false, length = 255)
    private String password;

    /** LINE 自動建立的會員沒有 Email，為 null */
    @Column(length = 100)
    private String email;

    /** LINE 自動建立的會員沒有手機，為 null */
    @Column(length = 20)
    private String phone;

    @Column(name = "real_name", length = 50)
    private String realName;

    /** 會員大頭照網址，由 FileStorageService.uploadMemberAvatar() 上傳後取得，選填 */
    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    /** 綁定的 LINE userId（LINE 登入用），未綁定為 null */
    @Column(name = "line_user_id", length = 64)
    private String lineUserId;

    /** 綁定的 Google 帳號 ID（ID token 的 sub，Google 登入用），未使用為 null */
    @Column(name = "google_sub", length = 64)
    private String googleSub;

    @Column(nullable = false)
    @Builder.Default
    private Integer status = 1;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Vehicle> vehicles = new ArrayList<>();

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "member")
    @Builder.Default
    private List<Reservation> reservations = new ArrayList<>();

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "member")
    @Builder.Default
    private List<MemberCoupon> memberCoupons = new ArrayList<>();
}
