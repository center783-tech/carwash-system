-- =========================================================
-- V030: LINE 登入會自動建立會員，LINE 不提供 Email / 手機，改為可空白（之後由會員在個人資料補填）
-- email 的 UNIQUE 保留：MySQL 的 UNIQUE 允許多筆 NULL
-- =========================================================
ALTER TABLE members MODIFY email VARCHAR(100) NULL;
ALTER TABLE members MODIFY phone VARCHAR(20) NULL;
