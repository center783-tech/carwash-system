-- =========================================================
-- V035: 洗車前照片
--   每張照片屬於一筆線上預約或一筆現場單（兩者擇一）
--   category : INTERIOR（車內）/ EXTERIOR（車外）
--   url      : MinIO 的公開網址（bucket carwash-order-photos）
-- =========================================================
CREATE TABLE order_photos (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    reservation_id   BIGINT       NULL,
    walk_in_order_id BIGINT       NULL,
    category         VARCHAR(20)  NOT NULL,
    url              VARCHAR(500) NOT NULL,
    employee_id      BIGINT       NULL COMMENT '上傳的操作人（平板）；後台網頁上傳為 NULL',
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_photo_reservation FOREIGN KEY (reservation_id)   REFERENCES reservations (id),
    CONSTRAINT fk_photo_walk_in     FOREIGN KEY (walk_in_order_id) REFERENCES walk_in_orders (id),
    CONSTRAINT fk_photo_employee    FOREIGN KEY (employee_id)      REFERENCES employees (id),
    INDEX idx_photo_reservation (reservation_id),
    INDEX idx_photo_walk_in (walk_in_order_id)
);
