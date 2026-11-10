-- =========================================================
-- V033: 現場訂單和線上預約共用停車區名額
--   zone_id            : 現場單佔用的停車區（舊資料為 NULL，不佔名額）
--   estimated_end_time : 預估完成時間 = 下單時間 + 各服務時長加總；完成前都算佔用
--   member_id          : 依車牌／電話對應到的會員（現場客人不用註冊，對不到就是 NULL）
--   client_request_id  : 平板產生的單號，離線暫存後重送時避免重複建單
-- =========================================================
ALTER TABLE walk_in_orders
    ADD COLUMN member_id          BIGINT      NULL AFTER phone,
    ADD COLUMN zone_id            BIGINT      NULL AFTER employee_id,
    ADD COLUMN estimated_end_time TIME        NULL AFTER order_time,
    ADD COLUMN client_request_id  VARCHAR(64) NULL,
    ADD CONSTRAINT fk_walkin_member FOREIGN KEY (member_id) REFERENCES members (id),
    ADD CONSTRAINT fk_walkin_zone   FOREIGN KEY (zone_id)   REFERENCES parking_zones (id),
    ADD CONSTRAINT uk_walkin_client_request UNIQUE (client_request_id),
    ADD INDEX idx_walkin_zone_date (zone_id, order_date, status),
    ADD INDEX idx_walkin_plate (plate_number);

-- 既有訂單補上預估完成時間（不超過當天 23:59:59）
UPDATE walk_in_orders o
    JOIN (SELECT wos.order_id, SUM(s.duration_minutes) AS minutes
          FROM walk_in_order_services wos
          JOIN services s ON s.id = wos.service_id
          GROUP BY wos.order_id) d ON d.order_id = o.id
SET o.estimated_end_time = LEAST(ADDTIME(o.order_time, SEC_TO_TIME(d.minutes * 60)), CAST('23:59:59' AS TIME));

UPDATE walk_in_orders SET estimated_end_time = order_time WHERE estimated_end_time IS NULL;

-- 給預設值：萬一部署失敗回滾到舊版 JAR，舊程式不會寫這個欄位，仍然可以建立現場單
ALTER TABLE walk_in_orders MODIFY estimated_end_time TIME NOT NULL DEFAULT '00:00:00';
