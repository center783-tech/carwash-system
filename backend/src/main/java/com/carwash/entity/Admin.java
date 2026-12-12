package com.carwash.entity;

import com.carwash.constant.AdminRole;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "admins")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Admin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所屬分店；null 代表總部（ADMIN，可看全部分店） */
    @Column(name = "branch_id")
    private Long branchId;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @ToString.Exclude
    @Column(nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private AdminRole role = AdminRole.ADMIN;

    @Column(nullable = false)
    @Builder.Default
    private Integer status = 1;

    /** AES-256-GCM 加密後的 TOTP 密鑰；未設定為 null。不可輸出到 log 或 API */
    @ToString.Exclude
    @Column(name = "totp_secret_enc", length = 255)
    private String totpSecretEnc;

    /** 完成啟用確認才為 true；false 時登入行為與沒有 2FA 時完全相同 */
    @Column(name = "totp_enabled", nullable = false)
    @Builder.Default
    private Boolean totpEnabled = false;

    @Column(name = "totp_confirmed_at")
    private LocalDateTime totpConfirmedAt;

    @Column(name = "totp_failed_attempts", nullable = false)
    @Builder.Default
    private Integer totpFailedAttempts = 0;

    @Column(name = "totp_locked_until")
    private LocalDateTime totpLockedUntil;

    /** 最後一次驗證成功的時間步（epoch 秒 / 30），防重放 */
    @Column(name = "totp_last_used_step")
    private Long totpLastUsedStep;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
