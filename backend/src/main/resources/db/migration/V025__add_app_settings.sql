-- =========================================================
-- V025: 系統設定 (app_settings)，簡單的 key / value 設定表
-- weather.city：首頁天氣顯示哪個縣市（後台管理總覽可調整），預設台北市
-- =========================================================
CREATE TABLE app_settings (
    setting_key   VARCHAR(50)  PRIMARY KEY,
    setting_value VARCHAR(200) NOT NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

INSERT INTO app_settings (setting_key, setting_value) VALUES ('weather.city', 'TAIPEI');
