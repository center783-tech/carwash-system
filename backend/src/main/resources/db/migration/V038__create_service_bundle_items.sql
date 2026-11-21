-- =========================================================
-- V038: 組合優惠改用關聯表
--   原本 services.bundle_item_ids 存逗號分隔字串（例如 "1,3,4"），沒有外鍵、
--   也查不到「哪些組合包含某個單項」；改成 service_bundle_items 一列一個單項。
--   sort_order 保留原本字串裡的順序；不存在的服務 id 直接略過。
-- =========================================================
CREATE TABLE service_bundle_items (
    bundle_id  BIGINT NOT NULL,   -- 組合（services.id，is_bundle = 1）
    item_id    BIGINT NOT NULL,   -- 組合內的單項（services.id）
    sort_order INT    NOT NULL,   -- 顯示順序，從 1 開始
    PRIMARY KEY (bundle_id, item_id),
    KEY idx_service_bundle_items_item (item_id),
    CONSTRAINT fk_service_bundle_items_bundle FOREIGN KEY (bundle_id) REFERENCES services (id),
    CONSTRAINT fk_service_bundle_items_item FOREIGN KEY (item_id) REFERENCES services (id)
);

INSERT IGNORE INTO service_bundle_items (bundle_id, item_id, sort_order)
SELECT s.id, j.item_id, j.ord
FROM services s
JOIN JSON_TABLE(CONCAT('[', s.bundle_item_ids, ']'), '$[*]'
        COLUMNS (ord FOR ORDINALITY, item_id BIGINT PATH '$')) j
JOIN services c ON c.id = j.item_id
WHERE s.is_bundle = 1
  AND s.bundle_item_ids IS NOT NULL
  AND TRIM(s.bundle_item_ids) <> '';

ALTER TABLE services DROP COLUMN bundle_item_ids;
