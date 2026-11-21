-- =========================================================
-- V037: 樂觀鎖版本欄位（JPA @Version）
--   兩個人同時修改同一筆預約／現場單／會員優惠券時，後存的會失敗，不會默默蓋掉先存的
--   既有資料從 0 開始
-- =========================================================
ALTER TABLE reservations   ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE walk_in_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE member_coupons ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
