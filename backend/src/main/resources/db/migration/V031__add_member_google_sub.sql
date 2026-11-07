-- =========================================================
-- V031: 會員綁定 Google 帳號（Google 登入用）
-- google_sub 是 Google 帳號的唯一 ID（ID token 的 sub），未使用 Google 登入為 NULL
-- =========================================================
ALTER TABLE members ADD COLUMN google_sub VARCHAR(64) NULL;
ALTER TABLE members ADD CONSTRAINT uk_members_google_sub UNIQUE (google_sub);
