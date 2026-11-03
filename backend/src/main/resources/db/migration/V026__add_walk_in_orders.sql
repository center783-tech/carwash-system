-- =========================================================
-- V026: 現場訂單 (walk_in_orders)，由現場操作台 App 建立
-- 現場一律收現金；營收以 paid_at 不為 NULL 且未刪除者認列，納入後台營收報表
-- deleted 為軟刪除，保留紀錄供稽核
-- =========================================================
CREATE TABLE walk_in_orders (
    id                       BIGINT        PRIMARY KEY AUTO_INCREMENT,
    plate_number             VARCHAR(20)   NOT NULL,
    phone                    VARCHAR(20)   NULL,
    service_id               BIGINT        NOT NULL,
    employee_id              BIGINT        NULL,
    operated_by_employee_id  BIGINT        NULL,
    status                   VARCHAR(20)   NOT NULL,
    original_amount          DECIMAL(10,2) NOT NULL,
    discount_amount          DECIMAL(10,2) NOT NULL DEFAULT 0,
    paid_amount              DECIMAL(10,2) NULL,
    payment_method           VARCHAR(30)   NULL,
    paid_at                  DATETIME      NULL,
    order_date               DATE          NOT NULL,
    order_time               TIME          NOT NULL,
    deleted                  TINYINT(1)    NOT NULL DEFAULT 0,
    created_at               DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_walkin_service  FOREIGN KEY (service_id)  REFERENCES services (id),
    CONSTRAINT fk_walkin_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    INDEX idx_walkin_date (order_date, deleted)
);
