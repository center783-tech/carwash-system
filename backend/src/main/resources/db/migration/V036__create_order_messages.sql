-- =========================================================
-- V036: 洗車前照片的店家留言（給會員看）
--   每筆線上預約或現場單最多一則（兩者擇一），可修改；清空即刪除
-- =========================================================
CREATE TABLE order_messages (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    reservation_id   BIGINT       NULL,
    walk_in_order_id BIGINT       NULL,
    message          VARCHAR(500) NOT NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_message_reservation FOREIGN KEY (reservation_id)   REFERENCES reservations (id),
    CONSTRAINT fk_message_walk_in     FOREIGN KEY (walk_in_order_id) REFERENCES walk_in_orders (id),
    UNIQUE KEY uk_message_reservation (reservation_id),
    UNIQUE KEY uk_message_walk_in (walk_in_order_id)
);
