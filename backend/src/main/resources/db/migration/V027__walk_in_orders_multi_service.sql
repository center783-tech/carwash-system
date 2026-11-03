-- =========================================================
-- V027: 現場訂單可複選服務項目
-- 以關聯表 walk_in_order_services 取代 walk_in_orders.service_id
-- =========================================================
CREATE TABLE walk_in_order_services (
    order_id   BIGINT NOT NULL,
    service_id BIGINT NOT NULL,
    PRIMARY KEY (order_id, service_id),
    CONSTRAINT fk_wios_order   FOREIGN KEY (order_id)   REFERENCES walk_in_orders (id),
    CONSTRAINT fk_wios_service FOREIGN KEY (service_id) REFERENCES services (id)
);

INSERT INTO walk_in_order_services (order_id, service_id)
SELECT id, service_id FROM walk_in_orders;

ALTER TABLE walk_in_orders DROP FOREIGN KEY fk_walkin_service;
ALTER TABLE walk_in_orders DROP COLUMN service_id;
