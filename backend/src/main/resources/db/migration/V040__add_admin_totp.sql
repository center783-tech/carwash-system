-- =========================================================
-- V040: 後台帳號 TOTP 兩步驟驗證（Google Authenticator）
--   totp_secret_enc    ：AES-256-GCM 加密後的密鑰（Base64，含 IV），未設定為 NULL
--   totp_enabled       ：完成啟用確認才為 1；既有帳號預設 0，部署後不影響任何人登入
--   totp_last_used_step：最後一次驗證成功的 30 秒時間步，防止同一組驗證碼重複使用
--   備用碼只存 BCrypt 雜湊，每組只能用一次
-- =========================================================
ALTER TABLE admins
    ADD COLUMN totp_secret_enc       VARCHAR(255) NULL,
    ADD COLUMN totp_enabled          TINYINT(1)   NOT NULL DEFAULT 0,
    ADD COLUMN totp_confirmed_at     DATETIME     NULL,
    ADD COLUMN totp_failed_attempts  INT          NOT NULL DEFAULT 0,
    ADD COLUMN totp_locked_until     DATETIME     NULL,
    ADD COLUMN totp_last_used_step   BIGINT       NULL;

CREATE TABLE admin_totp_backup_codes (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    admin_id   BIGINT       NOT NULL,
    code_hash  VARCHAR(100) NOT NULL,
    used_at    DATETIME     NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_totp_backup_admin FOREIGN KEY (admin_id) REFERENCES admins (id) ON DELETE CASCADE,
    KEY idx_totp_backup_admin (admin_id)
);
