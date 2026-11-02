-- =========================================================
-- V024: 班別設定 (session_overrides)
-- 營業班別：上午班 08:00-12:00、下午班 13:00-17:00（預設營業）、晚班 19:00-22:00（預設不營業）。
-- 這張表只記錄「和預設不同」的日子：上午班/下午班休息、或晚班加開。
-- =========================================================
CREATE TABLE session_overrides (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    override_date DATE        NOT NULL,
    period        VARCHAR(10) NOT NULL,
    is_open       TINYINT     NOT NULL,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_session_override UNIQUE (override_date, period)
);
