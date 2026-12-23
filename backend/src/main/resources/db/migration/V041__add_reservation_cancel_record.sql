-- =========================================================
-- V041: 預約取消紀錄（誰、何時、從哪裡取消）
--   cancel_source             ：MEMBER 會員自行取消／STORE 店家取消／UNPAID_TIMEOUT 逾時未付款自動取消
--   cancelled_by_admin_id     ：店家取消時登入的後台帳號
--   cancelled_by_employee_id  ：店家取消時平板選的操作人；網頁取消沒有
--   *_name                    ：取消當下的名稱。刻意不加外鍵，帳號或員工之後改名、停用、刪除都不影響紀錄
--   既有資料全部為 NULL（上線前沒有紀錄）
--   INSTANT 只改表定義、不重建資料表；資料庫不支援時會直接失敗，不會默默改用長時間鎖表的方式
-- =========================================================
ALTER TABLE reservations
    ADD COLUMN cancelled_at               DATETIME    NULL,
    ADD COLUMN cancel_source              VARCHAR(20) NULL,
    ADD COLUMN cancelled_by_admin_id      BIGINT      NULL,
    ADD COLUMN cancelled_by_account_name  VARCHAR(50) NULL,
    ADD COLUMN cancelled_by_employee_id   BIGINT      NULL,
    ADD COLUMN cancelled_by_employee_name VARCHAR(50) NULL,
    ALGORITHM = INSTANT;
