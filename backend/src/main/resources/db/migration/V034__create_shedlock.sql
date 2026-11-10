-- =========================================================
-- V034: ShedLock 排程鎖
-- 後端之後若開多台，同一個 @Scheduled 排程同一時間只會有一台執行
-- =========================================================
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
