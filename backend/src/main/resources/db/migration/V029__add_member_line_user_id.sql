-- =========================================================
-- V029: 會員綁定 LINE 帳號（LINE 登入用）
-- line_user_id 是 LINE 的 userId（U 開頭 33 字元），同一個 LINE 帳號只能綁一位會員；未綁定為 NULL
-- =========================================================
ALTER TABLE members ADD COLUMN line_user_id VARCHAR(64) NULL;
ALTER TABLE members ADD CONSTRAINT uk_members_line_user_id UNIQUE (line_user_id);
