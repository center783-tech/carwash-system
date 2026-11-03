-- =========================================================
-- V028: 一筆預約可選多項服務
-- reservation_services 存該預約的全部服務；reservations.service_id 保留為「主要服務」(第一個選的)，
-- 舊的付款、藍新、員工技能等流程繼續沿用它。
-- =========================================================
CREATE TABLE reservation_services (
    reservation_id BIGINT NOT NULL,
    service_id     BIGINT NOT NULL,
    PRIMARY KEY (reservation_id, service_id),
    CONSTRAINT fk_resv_services_reservation FOREIGN KEY (reservation_id) REFERENCES reservations (id),
    CONSTRAINT fk_resv_services_service     FOREIGN KEY (service_id)     REFERENCES services (id)
);

INSERT INTO reservation_services (reservation_id, service_id)
SELECT id, service_id FROM reservations;
