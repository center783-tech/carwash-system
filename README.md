# 洗車系統 Carwash System

線上洗車預約系統。會員可瀏覽服務、登記車輛、預約並線上付款、使用優惠券與留下評價;後台人員可管理服務項目、員工排班、預約、優惠券、停車區與公休日,管理員另可查看營收報表。店內另有 Flutter 平板操作台,處理現場開單、收款與線上預約報到。

## 功能

**會員端**
- 註冊 / 登入、個人資料與大頭照、Email 驗證碼修改密碼
- 瀏覽洗車服務項目(免登入)
- 車輛管理
- 建立 / 查詢 / 取消預約(依員工排班與停車區名額判斷可預約時段,每 10 分鐘一格)
  - 會員只能在預約開始前 2 小時以上(含剛好 2 小時)自行取消,之後需聯絡店家;後台取消與逾時未付款自動取消不受限。時數設定在 `backend/src/main/java/com/carwash/constant/SelfCancelPolicy.java`
  - 超過期限才付款時,付款前會先提醒已無法自行取消
  - 預約取消後寄 Email 通知會員(含取消原因與退款狀態)
- 付款:藍新金流(NewebPay)或現金
- 優惠券領取與兌換
- 服務評價(可附圖)

**後台管理端**(`/carwash/admin/login`)
- 總覽、預約管理(確認 / 完成 / 取消;線上付款自動退款,現金由店家自行退款)、服務項目管理
- 員工管理、員工排班與請假
- 優惠券建立與批次發放(發放時寄 Email 通知)
- 停車區管理、公休日管理
- 營收報表,可匯出 Excel(`ADMIN` 與 `MANAGER`,店長只看自己分店)

**平板操作台**(`staff_app/`,Android 平板橫放使用)
- 現場開單並收現金:車牌與電話置頂、車牌自動補連字號、服務可複選、自動計算金額
- 現場佇列與線上預約(確認 / 收現金 / 完成),新預約進來有提示音與紅點
- 歷史訂單、當日收款統計
- 操作人選擇(可設 PIN 碼);還沒選操作人就結帳時直接跳出員工名單
- 車牌 / 電話對應會員,顯示來店次數與可用優惠券
- 斷網時訂單先暫存在平板,恢復連線後自動補送
- 按返回鍵先詢問是否退出;App 內強制更新

**角色**:`MEMBER`(會員)、`EMPLOYEE`(一般員工,僅能查看總班表與公休日、修改自己密碼)、`STAFF`(後台人員,負責所屬分店預約、現場操作與日常營運)、`MANAGER`(店長,含所屬分店營收報表、後台帳號管理與操作台 PIN 碼設定)、`ADMIN`(總部管理員,具備店長的全部權限,並可跨分店切換與管理分店、重置帳號兩步驟驗證)。

## 技術棧

| 層級 | 技術 |
| --- | --- |
| 前端 | Vue 3、Vite 5、Vue Router、Pinia、Element Plus、Axios、ExcelJS |
| 平板操作台 | Flutter 3.47(Android)、Provider、Dio |
| 後端 | Java 21、Spring Boot 4、Spring Security(JWT)、Spring Data JPA、Flyway、springdoc(Swagger) |
| 資料庫 | MySQL 8.4(schema 由 Flyway 管理) |
| 快取 | Redis 7(服務清單 / 排班快取、登入失敗鎖定、驗證碼) |
| 檔案儲存 | MinIO(S3 相容,存放服務圖片、評價附圖、大頭照) |
| 金流 | 藍新金流 NewebPay(預設測試環境) |
| 寄信 | Gmail SMTP |
| 部署 | Docker Compose、Nginx、GitHub Actions → AWS EC2 |

## 專案結構

```
carwash-system/
├── backend/                 Spring Boot 後端
│   ├── src/main/java/com/carwash/
│   │   ├── controller/      REST API
│   │   ├── service/         商業邏輯
│   │   ├── repository/      JPA Repository
│   │   ├── entity/          資料表實體
│   │   ├── security/        JWT 驗證與權限
│   │   └── config/          Security、Redis、MinIO、藍新金流等設定
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/    Flyway 資料表腳本(V001 ~ V034)
│   ├── Dockerfile
│   └── .env.example         後端環境變數範本
├── frontend/                Vue 3 前端
│   ├── src/views/           會員端與 admin/ 後台頁面
│   ├── src/api/             API 呼叫
│   ├── nginx/default.conf   容器內 Nginx 設定
│   └── Dockerfile
├── staff_app/               Flutter 現場操作台(平板)
│   ├── lib/                 畫面、API、狀態管理;lib/update/ 是 App 內更新
│   ├── android/             Android 設定(簽名、安裝更新權限)
│   └── test/                Flutter 測試
├── scripts/backup-mysql.sh  資料庫每日備份腳本
├── docker-compose.yml       MySQL + Redis + MinIO + 後端 + 前端
├── .env.example             docker-compose 用的環境變數範本
└── .github/workflows/
    ├── deploy.yml           後端與前端:測試並部署到 EC2
    └── staff-app.yml        平板 App:測試、build APK、上傳更新檔到 EC2
```

## 快速開始(Docker Compose,建議)

需要:Docker 與 Docker Compose。

```bash
# 1. 複製環境變數範本
cp .env.example .env                    # docker-compose 用(資料庫 / Redis / MinIO 密碼、埠號)
cp backend/.env.example backend/.env    # 後端用(JWT、Gmail、藍新金流)

# 2. 編輯兩個 .env
#    - .env:把 change_me_* 改成自己的密碼
#    - backend/.env:至少設定 JWT_SECRET(32 bytes 以上),例如 openssl rand -base64 32

# 3. 啟動
docker compose up -d --build
```

啟動後:

| 項目 | 網址 |
| --- | --- |
| 網站(會員端) | http://localhost:8080/carwash/ |
| 後台登入 | http://localhost:8080/carwash/admin/login |
| MinIO 管理介面 | http://localhost:9001(只綁本機 127.0.0.1) |
| MySQL(外部工具連線) | `localhost:3307`(只綁本機 127.0.0.1,區網與外網連不到) |

說明:
- 容器內由 `docker-compose.yml` 覆蓋 `backend/.env` 的資料庫、Redis、MinIO 連線位址,不需要自己改。
- 後端不對外開埠,前端 Nginx 會把 `/api/` 轉發到後端、`/files/` 轉發到 MinIO。
- 資料庫資料表在後端首次啟動時由 Flyway 自動建立。

## 本機開發

需要:JDK 21、Node.js 20、MySQL 8、Redis、MinIO。

```bash
# 後端(預設 http://localhost:8081)
cd backend
cp .env.example .env     # 填入 DB_PASSWORD、JWT_SECRET 等
./mvnw spring-boot:run

# 前端(http://localhost:5300/carwash/,/api 會代理到 localhost:8081)
cd frontend
npm install
npm run dev
```

先在 MySQL 建立資料庫 `carwash_db`(可參考 `backend/create-database.sql`),資料表會由 Flyway 建立。

## 環境變數

**根目錄 `.env`**(docker-compose 使用)

| 變數 | 說明 |
| --- | --- |
| `MYSQL_ROOT_PASSWORD` | MySQL root 密碼(必填) |
| `DB_APP_USER` / `DB_APP_PASSWORD` | 後端連資料庫用的專用帳號(只對 `carwash_db` 有權限),建議設定;沒設定時後端退回用 root。見下方「資料庫專用帳號」 |
| `REDIS_PASSWORD` | Redis 密碼(必填) |
| `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` | MinIO 帳密(必填,密碼至少 8 字元) |
| `WEB_PORT` | 網站對外埠號,預設 `8080` |
| `APP_BASE_URL` | 前端網址(含 `/carwash`),優惠券通知信的連結會用到 |
| `CORS_ALLOWED_ORIGINS` | 允許呼叫 API 的前端網域,逗號分隔 |
| `SWAGGER_ENABLED` | 是否開啟 Swagger,預設 `false` |

**`backend/.env`**(後端使用)

| 變數 | 說明 |
| --- | --- |
| `JWT_SECRET` | JWT 簽章密鑰(必填,至少 32 bytes);不要沿用 `.env.example` 的範例值,否則啟動時會記 ERROR |
| `REJECT_PLACEHOLDER_SECRETS` | 設 `true` 時,`JWT_SECRET` 仍是範例值就拒絕啟動;預設 `false`(只記 ERROR),換掉範例值後再開 |
| `TOTP_ENC_KEY` | **必填**:後台兩步驟驗證密鑰的 AES-256 加密金鑰,`openssl rand -base64 32` 產生;缺少或長度不對時後端無法啟動,遺失後已啟用 2FA 的帳號都要重置 |
| `TOTP_REQUIRED_FOR_ADMIN` | 設 `true` 時,尚未啟用 2FA 的總部管理員登入後只能做設定;預設 `false` |
| `JWT_EXPIRATION_MS` / `JWT_ADMIN_EXPIRATION_MS` | 會員 / 後台 token 有效期,預設 24 小時 / 8 小時 |
| `DB_URL` `DB_USERNAME` `DB_PASSWORD` | MySQL 連線(本機開發用) |
| `REDIS_HOST` `REDIS_PORT` `REDIS_PASSWORD` | Redis 連線(本機開發用) |
| `MINIO_ENDPOINT` `MINIO_ACCESS_KEY` `MINIO_SECRET_KEY` | MinIO 連線(本機開發用) |
| `GMAIL_USERNAME` / `GMAIL_PASSWORD` | 寄信用 Gmail 帳號與應用程式密碼 |
| `NEWEBPAY_MERCHANT_ID` `NEWEBPAY_HASH_KEY` `NEWEBPAY_HASH_IV` | 藍新金流商店資料 |
| `NEWEBPAY_RETURN_URL` / `NEWEBPAY_NOTIFY_URL` | 藍新回呼網址,必須是公開網址(本機可用 ngrok) |
| `SWAGGER_ENABLED` | 本機開發設 `true` 可開啟 Swagger |

> `.env` 含密碼與金鑰,已列入 `.gitignore`,請勿提交。

## 預設後台帳號

資料庫初始化時會建立一組管理員帳號:`admin` / `admin`。
**首次登入後請立刻到後台「帳號安全」頁修改密碼,正式環境務必不要沿用。**
後端每次啟動時會檢查:後台帳號的密碼是 `admin` 或和帳號相同時,會在 log 記一筆 ERROR(只列帳號名稱)。

## 資料庫專用帳號

後端不需要用 root 連資料庫。在根目錄 `.env` 設定 `DB_APP_USER`、`DB_APP_PASSWORD` 後:

- **全新的資料庫(volume 還不存在)**:`docker compose up` 時 MySQL 會自動建立這個帳號,對 `carwash_db` 有全部權限(Flyway 需要建表),碰不到其他資料庫與系統庫。
- **已有資料的 volume**:MySQL 不會重新初始化,要手動建立一次,再設定 `.env` 並重啟後端:

```sql
-- 用 root 登入 MySQL 執行(密碼換成自己的)
CREATE USER 'carwash_app'@'%' IDENTIFIED BY '請換成強密碼';
GRANT ALL PRIVILEGES ON carwash_db.* TO 'carwash_app'@'%';
FLUSH PRIVILEGES;
```

沒設定 `DB_APP_USER` 時行為和以前相同(後端用 root),所以不會影響既有環境。

## API 文件

設定 `SWAGGER_ENABLED=true` 後,開啟 `http://localhost:8081/swagger-ui.html`(Docker 部署需先把 `docker-compose.yml` 中 backend 的 `ports` 註解打開)。

主要 API 路徑:

| 路徑 | 說明 |
| --- | --- |
| `/api/members/**` | 會員註冊、登入、資料、車輛 |
| `/api/services/**` | 服務項目(GET 公開) |
| `/api/reservations/**` | 預約 |
| `/api/payments/**` | 付款與藍新金流回呼 |
| `/api/coupons/**` | 優惠券 |
| `/api/reviews/**` | 評價 |
| `/api/employees/**` | 員工與排班(後台) |
| `/api/zones/**` | 停車區名額 |
| `/api/admin/**` | 後台登入、報表、公休日、停車區管理 |
| `/api/files/**` | 圖片上傳 |

## 多分店

一套系統、多間分店，資料以 `branch_id` 隔離（Flyway `V039`，既有資料全部歸入「總店」id = 1）。

- **各店獨立**：會員（帳號、Email 每間分店各自唯一，同一個 Email 可在不同分店各註冊一次）、車輛、服務項目與價格、組合優惠、員工與排班、車位區、休息日與班別、優惠券、評價、預約、現場單、天氣縣市。
- **後台角色**：`ADMIN` 總部（`branch_id` 為空，可切換或合併查看全部分店、管理分店）；`MANAGER` 店長（只管自己分店，含營收報表與帳號）；`STAFF` 後台人員、`EMPLOYEE` 一般員工（固定自己的分店）。
- **會員網頁**：註冊、登入、忘記帳號／密碼前先選分店（只有一間營業中時不顯示）；登入後帳號屬於那間分店。LINE／Google 登入的分店隨 `authorize-url?branchId=` 帶入。
- **後台**：總部在導覽列切換分店；「分店管理」新增分店；新分店可在「服務項目」選到該分店後，用「從其他分店複製」帶入服務與組合。
- **平板**：用該分店的店員／店長帳號登入即可，分店由帳號決定，畫面上方顯示分店名稱；總部帳號登入平板時視為總店。
- **相容**：舊版前端、舊版平板沒帶分店時一律視為總店。
- 上線前先備份資料庫；步驟與還沒完成的項目見本機的 `AGENTS.md`。

## 線上預約與現場操作台互通

- **共用車位名額**:現場單會佔用一個停車區車位,從開單到按「完成」(車開走)為止。
  線上可預約時段 = 停車區容量 − 線上預約 − 還沒完成的現場單;現場開單時也會扣掉接下來的線上預約。
  車位已滿或指派的員工正在忙時,後端回 `409`,平板跳出確認視窗,按「仍要繼續」才會建立(`force=true`)。
- **即時推播**:平板連 `GET /api/staff/events`(SSE),預約、付款、現場單一有變動就立刻重新載入;
  推播斷線時自動退回每 20 秒輪詢。後端連線放在記憶體,只適用單台後端。
- **斷網暫存**:平板連不到伺服器時,已收現金的現場單先存在平板,恢復連線後自動補送;
  每張單帶 `clientRequestId`,重送不會重複建單。
- **現場客人對應會員**:平板輸入車牌或電話時查 `GET /api/staff/customers/lookup`,
  對到會員就把現場單掛到會員身上,並顯示來店次數與可用優惠券。

**EC2 上的 Nginx 需要加這段**(放在 `location /api/` 之前),否則推播會被緩衝或 60 秒就斷線:

```nginx
location /api/staff/events {
    proxy_pass http://127.0.0.1:8081;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_set_header Host $http_host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_buffering off;
    proxy_cache off;
    proxy_read_timeout 1h;
}
```

## 平板操作台(staff_app)

需要:Flutter 3.47、Android SDK。

```bash
cd staff_app
flutter pub get
flutter run                                   # 連 lib/config.dart 的預設 API
flutter run --dart-define=MOCK_STAFF=true     # 不連後端,用記憶體假資料
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8081/api   # 模擬器連本機後端
flutter test
```

可用 `--dart-define` 覆寫的設定(見 `lib/config.dart`):

| 變數 | 預設值 |
| --- | --- |
| `API_BASE_URL` | 見 `staff_app/lib/config.dart` |
| `UPDATE_BASE_URL` | 見 `staff_app/lib/config.dart` |
| `MOCK_STAFF` | `false` |

**正式版 APK**:店裡平板是 ARM 架構,只 build arm64:

```bash
flutter build apk --release --target-platform android-arm64
# 產出 build/app/outputs/flutter-apk/app-release.apk
```

### 簽名金鑰

Release APK 用固定的簽名金鑰(`upload-keystore.jks`,別名 `upload`),平板才能直接覆蓋安裝新版、保留資料。

- 本機 build:`staff_app/android/key.properties` 指向金鑰檔(此檔與 `*.jks` 都已列入 `.gitignore`,不會提交):

  ```properties
  storePassword=<密碼>
  keyPassword=<密碼>
  keyAlias=upload
  storeFile=C:/Users/USER/carwash-staff-signing/upload-keystore.jks
  ```

  沒有 `key.properties` 時會退回 debug 金鑰,這種 APK 無法覆蓋安裝正式版。
- GitHub Actions:Secrets 設定 `STAFF_KEYSTORE_BASE64`(金鑰檔 base64)與 `STAFF_KEYSTORE_PASSWORD`;
  沒設定時 build 會直接失敗,不會改用 debug 金鑰。
- **金鑰檔與密碼務必另外備份**。遺失後新版無法覆蓋安裝,每台平板都要解除安裝重裝,App 內更新也會失效。

### App 內更新

- 推送 `staff_app/` 的修改到 `main` 後,`staff-app.yml` 會跑 analyze、test,build 簽好名的 APK,
  上傳到 EC2 的 `/home/ubuntu/carwash/staff-app/`,
  網址是 `https://gta-charlie.duckdns.org/carwash/staff-app/latest.json`。
  推送到 `dev` 則發布到測試環境;其他分支只 build,APK 可在 Actions 頁面的 Artifacts 下載(保留 14 天)。
  平板實際檢查的位址是 build 時的 `UPDATE_BASE_URL`(預設值見 `staff_app/lib/config.dart`)。
- 版本號(versionCode)由 CI 自動設為 `1000 + 執行編號`,不用手動改 `pubspec.yaml`。
- 平板 App 開啟時、從背景回來時、以及每 3 小時檢查一次;有新版就跳出**強制更新**視窗(不能關閉),
  按「立即更新」下載後,在系統安裝畫面按「安裝」。第一次會要求允許「安裝不明應用程式」。
  只有 Android release 版會檢查,`flutter run` 開發時不會跳出。
- 想改成可以「稍後」更新:把 `staff-app.yml` 產生的 `latest.json` 裡 `force` 改成 `false`。
- 上傳用的是部署 EC2 那組 `EC2_SSH_KEY` 等設定;EC2 上會只保留最新 3 個 APK。
- 檢查是否上傳成功:瀏覽器打開上面的 `latest.json` 網址,看得到 JSON 即可。

**新平板或換過簽名金鑰時**要手動安裝一次:從 Actions 下載 APK 傳到平板安裝。
簽名不同時要先解除安裝舊版(解除安裝前確認沒有「待補送」的斷網訂單),之後就會自動更新。

## 維運

- **健康檢查**:`curl http://127.0.0.1:8081/actuator/health`(只在主機上連得到,Nginx 沒有轉發 `/actuator`)。
  部署流程會等它回 `UP` 才算成功,否則自動回滾。
- **排程鎖**:`@Scheduled` 排程加了 ShedLock(`shedlock` 資料表),之後開多台後端也不會重複執行。
- **資料庫備份**:

  ```bash
  cp scripts/backup.env.example /home/ubuntu/carwash/backup.env   # 填入 DB 帳密
  chmod 600 /home/ubuntu/carwash/backup.env
  bash scripts/backup-mysql.sh                                    # 先手動跑一次確認
  crontab -e   # 加入:17 3 * * * /home/ubuntu/carwash/scripts/backup-mysql.sh >> /home/ubuntu/carwash/backups/backup.log 2>&1
  ```

  預設保留 14 天;MySQL 搬進 Docker 後在 `backup.env` 填 `MYSQL_CONTAINER`;
  設定 `BACKUP_S3_URI` 會另外上傳一份到 S3。還原方式寫在腳本開頭。

- **EC2 主機 Nginx 要手動加的設定**(`frontend/nginx/default.conf` 是 Docker 版,EC2 另有自己的 Nginx,這些要在主機上設):
  1. 上傳圖片:先啟動 MinIO(Docker,`--restart unless-stopped`,埠只綁 `127.0.0.1:9000`),
     `backend/.env` 設 `MINIO_*` 與 `MINIO_PUBLIC_URL=https://gta-charlie.duckdns.org/files`,Nginx 加
     `location /files/ { proxy_pass http://127.0.0.1:9000/; proxy_set_header Host 127.0.0.1:9000; expires 7d; }`。
     沒做這步,洗車前照片與評價附圖都無法上傳或顯示。
  2. 平板推播:`/api/staff/events` 要關緩衝(見上面「線上預約與現場操作台互通」)。
  3. 登入限流:在 `http {}` 內加 `limit_req_zone $binary_remote_addr zone=carwash_auth:10m rate=5r/s;`,
     並把 `frontend/nginx/default.conf` 裡 `limit_req zone=carwash_auth ...` 那個 `location ~ ^/api/(members/...)` 區塊複製到主機設定(`proxy_pass` 改成 `http://127.0.0.1:8081`)。
  設定後 `sudo nginx -t && sudo systemctl reload nginx`。

## 測試

```bash
cd backend
./mvnw clean package   # 會一併執行單元測試,需要可連線的 MySQL 與 Redis

cd frontend
npm run lint           # ESLint
npm test               # Vitest(utils 單元測試)

cd staff_app
flutter test           # 平板操作台
```

## 部署

推送到 `main` 分支會觸發 GitHub Actions(`.github/workflows/deploy.yml`):

1. 測試後端、建置前端
2. 將 JAR 與前端靜態檔上傳到 EC2
3. 重啟後端並做健康檢查,失敗時自動回滾到上一版 JAR

只改到 `staff_app/` 或 `staff-app.yml` 時不會觸發這個部署,只會跑 `staff-app.yml`(見「App 內更新」)。

需要在 GitHub 設定:
- Secrets:`EC2_SSH_KEY`、`EC2_KNOWN_HOSTS`(選填)、`STAFF_KEYSTORE_BASE64`、`STAFF_KEYSTORE_PASSWORD`
- Variables:`EC2_HOST`、`EC2_USER`
- Environment:`production`

EC2 上的 `backend/.env` 需自行放置,不會由部署流程上傳。
