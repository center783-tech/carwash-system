-- =========================================================
-- 建立資料庫本身，這一步要在 Flyway migration (V001~V014) 之前手動執行一次。
-- 原因：Flyway 是連進 .env 裡 DB_URL 指定的那個資料庫（carwash_db）去跑 migration，
-- 但如果 carwash_db 這個 schema 根本不存在，Flyway 會直接連線失敗。
-- =========================================================
CREATE DATABASE IF NOT EXISTS carwash_db
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;
