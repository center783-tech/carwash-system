-- 分店：新增 branches，並讓各資料表所屬分店。
-- 既有資料全部歸入預設分店「總店」（id = 1），行為不變。
-- 會員、優惠券、服務項目、員工、車位區、公休日等都分店各自獨立；
-- 車輛、會員優惠券、評價、付款、排班、照片等透過所屬資料間接得知分店，不另外加欄位。
-- app_settings 的主鍵是 setting_key，每店設定改用 key 前綴處理，這裡不動。

CREATE TABLE branches (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(30)  NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    address     VARCHAR(200) NULL,
    phone       VARCHAR(20)  NULL,
    status      INT          NOT NULL DEFAULT 1,
    sort_order  INT          NOT NULL DEFAULT 0,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_branches_code UNIQUE (code)
);

INSERT INTO branches (id, code, name) VALUES (1, 'main', '總店');

-- 會員：帳號、Email、LINE、Google 都改成每店內唯一
ALTER TABLE members
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_members_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
ALTER TABLE members DROP INDEX username;
ALTER TABLE members DROP INDEX email;
ALTER TABLE members DROP INDEX uk_members_line_user_id;
ALTER TABLE members DROP INDEX uk_members_google_sub;
ALTER TABLE members
    ADD CONSTRAINT uk_members_branch_username UNIQUE (branch_id, username),
    ADD CONSTRAINT uk_members_branch_email UNIQUE (branch_id, email),
    ADD CONSTRAINT uk_members_branch_line UNIQUE (branch_id, line_user_id),
    ADD CONSTRAINT uk_members_branch_google UNIQUE (branch_id, google_sub);

-- 服務項目（價格、組合優惠每店自訂）
ALTER TABLE services
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_services_branch FOREIGN KEY (branch_id) REFERENCES branches(id);

-- 員工
ALTER TABLE employees
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_employees_branch FOREIGN KEY (branch_id) REFERENCES branches(id);

-- 車位區：名稱每店內唯一
ALTER TABLE parking_zones
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_parking_zones_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
ALTER TABLE parking_zones DROP INDEX name;
ALTER TABLE parking_zones ADD CONSTRAINT uk_parking_zones_branch_name UNIQUE (branch_id, name);

-- 公休日、時段開關：每店各自設定
ALTER TABLE closed_dates
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_closed_dates_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
ALTER TABLE closed_dates DROP INDEX closed_date;
ALTER TABLE closed_dates ADD CONSTRAINT uk_closed_dates_branch_date UNIQUE (branch_id, closed_date);

ALTER TABLE session_overrides
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_session_overrides_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
ALTER TABLE session_overrides DROP INDEX uk_session_override;
ALTER TABLE session_overrides
    ADD CONSTRAINT uk_session_override UNIQUE (branch_id, override_date, period);

-- 優惠券：代碼每店內唯一
ALTER TABLE coupons
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_coupons_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
ALTER TABLE coupons DROP INDEX code;
ALTER TABLE coupons ADD CONSTRAINT uk_coupons_branch_code UNIQUE (branch_id, code);

-- 訂單：直接記錄分店，報表與權限篩選不必層層 join
ALTER TABLE reservations
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_reservations_branch FOREIGN KEY (branch_id) REFERENCES branches(id),
    ADD INDEX idx_reservations_branch_date (branch_id, reservation_date);

ALTER TABLE walk_in_orders
    ADD COLUMN branch_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_walk_in_orders_branch FOREIGN KEY (branch_id) REFERENCES branches(id);

-- 後台帳號：branch_id 為 NULL 代表總部（ADMIN，可看全部分店）；
-- 店長（MANAGER）與員工（STAFF）一定要有所屬分店，既有 STAFF 歸總店
ALTER TABLE admins
    ADD COLUMN branch_id BIGINT NULL,
    ADD CONSTRAINT fk_admins_branch FOREIGN KEY (branch_id) REFERENCES branches(id);
UPDATE admins SET branch_id = 1 WHERE role <> 'ADMIN';
