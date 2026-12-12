# 後台兩步驟驗證（TOTP）上線與回滾計畫

適用範圍：總部管理員（ADMIN）、店長（MANAGER）、後台人員（STAFF）可以啟用 Google Authenticator；**只強制總部 ADMIN**，而且要等你手動打開。員工（EMPLOYEE）與會員不使用。

> 這份文件只是計畫，不會自動執行任何事。文件裡的指令與 SQL 都要由你在對應的環境手動執行，**不要把真實的金鑰、密碼貼進文件或 Git**。

## 0. 這次上線會發生什麼

- 部署後端時 Flyway 會執行 `V040__add_admin_totp.sql`：`admins` 加 6 個欄位、新增 `admin_totp_backup_codes` 表。全部是新增、有預設值，**所有帳號預設未啟用 2FA，部署後沒有人的登入方式會改變**。
- 舊版 token（沒有 `scope` 欄位）會被視為正式 token，已登入的人不會被登出。
- 後端新增**必填**環境變數 `TOTP_ENC_KEY`，沒有它後端無法啟動（見下一節）。
- 新增的設定都有預設值，除了 `TOTP_ENC_KEY` 之外都可以先不設。

## 1. 環境變數

| 變數 | 必填 | 預設 | 說明 |
| --- | --- | --- | --- |
| `TOTP_ENC_KEY` | **是** | 無 | 加密 TOTP 密鑰用的 AES-256 金鑰（Base64、解碼後剛好 32 bytes）。缺少、空白、不是 Base64、長度不對，後端都會啟動失敗並印出原因 |
| `TOTP_REQUIRED_FOR_ADMIN` | 否 | `false` | `true` 時，尚未啟用 2FA 的總部 ADMIN 登入後只能使用設定相關功能。**最後一步才打開** |
| `TOTP_ISSUER` | 否 | `CarwashAdmin` | 驗證器 App 裡顯示的名稱 |
| `REJECT_PLACEHOLDER_SECRETS` | 否 | `false` | `true` 時，`JWT_SECRET` 還是範例值就拒絕啟動。**先確認正式機的 `JWT_SECRET` 已換成隨機值再開**，否則部署會失敗 |
| `DB_APP_USER` / `DB_APP_PASSWORD` | 否 | 空（退回 root） | 後端連資料庫的專用帳號，見 README「資料庫專用帳號」。和 2FA 無關，是 Phase 4 的安全強化 |

### 產生 `TOTP_ENC_KEY`

```bash
openssl rand -base64 32
```

輸出一行 44 個字元左右的字串，這就是金鑰。**產生一次、存好、不要換。**

> **金鑰遺失或更換 = 所有已啟用 2FA 的帳號都無法驗證**（解不開密鑰，驗證時回 500）。此時只能把這些帳號的 2FA 全部重置（見第 5 節的 SQL）。請把它和 `JWT_SECRET` 一起備份在密碼管理員或其他安全的地方。目前沒有金鑰輪替功能。

## 2. 這些變數要加到哪裡

專案目前的正式環境是 EC2 上直接 `java -jar` 啟動（`deploy.yml`），後端從**啟動目錄下的 `.env`** 讀設定：

| 位置 | 要做的事 |
| --- | --- |
| **EC2：`/home/ubuntu/carwash/backend/.env`** | **加入 `TOTP_ENC_KEY=<剛產生的值>`**。這是部署前一定要做的。其餘變數視需要加 |
| 本機 `backend/.env` | 已由我加好（本機自己產生的金鑰，和正式機不同，也不要共用）。`.env` 不會進 Git |
| GitHub Actions secrets | **不需要**。測試用的假金鑰寫在 `backend/src/test/resources/application.yml`，只在測試時使用；正式 jar 不會讀到 |
| `docker-compose.yml`（本機或日後 Docker 部署） | backend 服務會讀 `backend/.env`，所以同樣只要把 `TOTP_ENC_KEY` 放進 `backend/.env`。若要用資料庫專用帳號，在根目錄 `.env` 設 `DB_APP_USER`、`DB_APP_PASSWORD` |

在 EC2 上加金鑰的方式（金鑰不要出現在指令歷史或螢幕上，建議用編輯器貼上）：

```bash
nano /home/ubuntu/carwash/backend/.env     # 加一行 TOTP_ENC_KEY=...
chmod 600 /home/ubuntu/carwash/backend/.env
grep -c '^TOTP_ENC_KEY=' /home/ubuntu/carwash/backend/.env    # 應該顯示 1（只確認有設，不印出內容）
```

### 如果忘了先加 `TOTP_ENC_KEY` 就部署

後端會因為缺少金鑰啟動失敗，`deploy.yml` 的健康檢查等不到 `UP`，**會自動回滾到上一版 jar**，網站不會中斷太久。注意 Flyway 可能已經先執行完 V040，這沒有問題：V040 只新增欄位與資料表，舊版程式不受影響。補上金鑰後重新部署即可。

## 3. 上線前檢查（你自己做）

- [ ] **備份正式資料庫**：`bash scripts/backup-mysql.sh`，確認備份檔存在。V040 會改資料表。
- [ ] EC2 的 `backend/.env` 已加入 `TOTP_ENC_KEY`，且金鑰已另外備份。
- [ ] **確認正式站後台預設帳號 `admin` 的密碼不是 `admin`**。種子帳號的預設密碼就是 `admin`，直接查資料庫確認，或先登入後台到「帳號安全」頁修改密碼。這比 2FA 更急。
- [ ] 確認 EC2 的 Nginx 對 `/api/` 有 `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`。驗證碼的 IP 頻率限制取這個標頭的**最後一個值**；沒設的話所有人都會被當成同一個 IP（或 Nginx 本機 IP）而共用額度。
- [ ] 後端的 8081 埠不對外開放（只讓 Nginx 連）。否則標頭可以被偽造，IP 限制會失效。
- [ ] EC2 安全群組：只開 80、443；SSH 22 限制為你自己的 IP；MySQL 3306、Redis 6379 不對外。
- [ ] 手機已安裝 Google Authenticator（或 Authy、Microsoft Authenticator）。

## 4. 上線順序

**一定要照順序，尤其是第 2 步在第 3 步之前。**

1. **部署後端與前端**（push 到 `main` 會觸發 `deploy.yml`）。
   - 這時沒人啟用 2FA，所有人登入行為不變。
   - 確認 `deploy.yml` 顯示 Deployment succeeded，登入後台一切正常。
   - 日誌若出現 `JWT_SECRET 還是範例值` 或 `仍在使用預設或和帳號相同的密碼` 的 ERROR，就是提醒你上面的檢查項目還沒做完。
2. **發佈新版平板 App，並確認所有平板都已更新。**
   - 改到 `staff_app/` 會觸發 `staff-app.yml` build APK 並上傳更新檔，App 開啟、回到前景時會檢查更新。
   - **舊版 App 看不懂兩步驟驗證的登入回應**。如果有平板還在舊版、而那個帳號已啟用 2FA，該平板會登入失敗。所以先確認平板都更新完，再進行下一步。
   - 現場共用的 STAFF 帳號**不要**啟用 2FA（平板上也沒有開放 STAFF 設定）。
3. **總部管理員自己設定 2FA。**
   1. 登入後台 → 選單「帳號安全」。
   2. 先在這一頁把預設或舊密碼改成新的強密碼（若還沒改）。
   3. 按「開始設定」，用手機掃 QR code（無法掃描就手動輸入畫面上的密鑰），輸入 6 位數驗證碼後按「啟用」。
   4. **把 10 組備用碼抄下或下載，存放在手機以外的地方**（密碼管理員、紙本都可以），勾選「已保存」才能完成。備用碼只會顯示這一次。
   5. 店長若要啟用，在自己的後台或平板「帳號安全」做同樣的步驟。
4. **驗證至少登入、登出各兩次都正常**：
   - 登出後再登入：輸入帳密 → 輸入驗證碼 → 進入後台。
   - 至少用備用碼登入一次（確認備用碼有效；用掉的那一組就作廢了，之後到「帳號安全」重新產生）。
   - 在平板用同一個總部或店長帳號登入一次。
   - 同一組驗證碼在同一個 30 秒內不能重複使用，這是正常的防重放。
5. **最後才打開強制**：確認所有總部 ADMIN 都已啟用 2FA 並驗證過之後，在 EC2 的 `backend/.env` 加 `TOTP_REQUIRED_FOR_ADMIN=true`，重新部署或重啟後端。
   - 打開後，尚未啟用的 ADMIN 登入只能使用設定功能，其他功能回 403；已啟用的人不受影響。
   - 已啟用且被強制的 ADMIN 在畫面上不能自行關閉 2FA。

## 5. 回滾與緊急處理

### 5.1 回滾方式

| 想做的事 | 做法 |
| --- | --- |
| 取消強制 | 把 `TOTP_REQUIRED_FOR_ADMIN` 改回 `false`（或刪掉這一行），重啟後端。已啟用的帳號仍然需要驗證碼 |
| 關閉某個帳號的 2FA | 到「帳號管理」按「重置驗證」（總部 ADMIN 才能對**其他**帳號操作）；或用下面的 SQL |
| 整個功能退回舊版 | 部署舊版 jar（`deploy.yml` 失敗時會自動做）。**資料表不用回滾**：V040 只新增欄位與資料表，舊版程式會忽略它們，已啟用 2FA 的帳號在舊版只需要帳密就能登入（等於 2FA 暫時失效） |

不需要也不應該刪掉 V040 新增的欄位或資料表。

### 5.2 重置某個帳號的 2FA（SQL）

在 EC2 上連到資料庫執行（Docker 的話用 `docker exec -it <mysql容器> mysql -uroot -p`；先用 `SELECT id, username, role, totp_enabled FROM admins;` 確認帳號）。**執行前先備份資料庫。**

```sql
-- 把 'boss' 換成要重置的帳號
UPDATE admins
SET totp_enabled = 0, totp_secret_enc = NULL, totp_confirmed_at = NULL,
    totp_failed_attempts = 0, totp_locked_until = NULL, totp_last_used_step = NULL
WHERE username = 'boss';

DELETE FROM admin_totp_backup_codes
WHERE admin_id = (SELECT id FROM admins WHERE username = 'boss');
```

這個帳號之後只需要帳號密碼就能登入。若 `TOTP_REQUIRED_FOR_ADMIN=true` 且該帳號是 ADMIN，登入後會被要求重新設定。

### 5.3 唯一的 ADMIN 手機遺失，而且沒有備用碼

1. 先確認是不是還有備用碼（紙本、密碼管理員）。有的話用備用碼登入，再到「帳號安全」重新產生備用碼、重新綁定新手機（先關閉再重新設定）。
2. 沒有備用碼、也沒有其他總部 ADMIN 可以幫你重置時，只能由有主機與資料庫權限的人處理：
   1. 備份資料庫。
   2. 用上面 5.2 的 SQL 重置該帳號。
   3. 若剛好被鎖定（驗證失敗太多次）而 Redis 還有計數，再清掉登入失敗與驗證碼頻率限制：
      ```bash
      # 帳號層的登入失敗計數（'boss' 換成帳號，小寫）
      redis-cli -a "$REDIS_PASSWORD" --no-auth-warning DEL "carwash:login:fail-count:admin:boss"
      # 驗證碼頻率限制的計數（key 會在 60 秒後自動過期，通常不用手動清）
      redis-cli -a "$REDIS_PASSWORD" --no-auth-warning --scan --pattern 'carwash:totp:rate:*'
      ```
   4. 用帳密登入，重新啟用 2FA，並**重新抄下備用碼**。
3. 建議平常就把備用碼存在兩個不同的地方，並建議保留第二位可以重置你的總部 ADMIN（目前後台無法新增 ADMIN，需要直接在資料庫建立，請評估是否需要）。

### 5.4 `TOTP_ENC_KEY` 遺失或換掉

症狀：已啟用 2FA 的帳號輸入帳密後驗證碼一律失敗（後端日誌出現「TOTP 密鑰解密失敗」）。處理：

1. 如果還找得到原本的金鑰，放回 `backend/.env` 後重啟即可，什麼都不用重置。
2. 找不到時，把所有已啟用的帳號用 5.2 的方式重置：
   ```sql
   UPDATE admins
   SET totp_enabled = 0, totp_secret_enc = NULL, totp_confirmed_at = NULL,
       totp_failed_attempts = 0, totp_locked_until = NULL, totp_last_used_step = NULL;
   DELETE FROM admin_totp_backup_codes;
   ```
   再放入新的 `TOTP_ENC_KEY`、重啟，每個人重新設定。

### 5.5 被鎖在外面的常見原因

| 狀況 | 處理 |
| --- | --- |
| 輸入錯誤 5 次，被鎖 15 分鐘 | 等 15 分鐘，或用 5.2 的 SQL 重置 |
| 驗證碼一直錯 | 檢查手機時間是否自動校準（TOTP 容許前後各一個 30 秒的誤差，不能更多） |
| 同一組驗證碼剛用過 | 等下一個 30 秒換新的驗證碼（防重放，正常行為） |
| 登入頁停留太久 | 帳密通過後 5 分鐘內要完成驗證，逾時會回到帳密畫面，重新登入即可 |
| 提示嘗試次數過多 | 同一個 IP 或同一個帳號每分鐘有上限，等一分鐘 |

## 6. 稽核紀錄

所有 2FA 事件（設定、啟用、停用、驗證成功／失敗、鎖定、備用碼使用、重置、改密碼）寫在後端日誌，logger 名稱 `TOTP_AUDIT`，格式例如：

```
event=VERIFY_FAIL adminId=1 username=boss ip=203.0.113.9
```

只記事件、帳號與 IP，不會記錄驗證碼、備用碼、密碼或密鑰。EC2 上可用 `grep TOTP_AUDIT /home/ubuntu/carwash/backend/backend.log` 查看。專案目前沒有稽核資料表，日誌也沒有自動輪替，請自行留意日誌檔大小。

## 7. 已知限制

- JWT 是無狀態的：**改密碼、重置 2FA 都不會讓已發出的 token 立刻失效**（後台 token 最長 8 小時）。懷疑帳號被盜用時，除了改密碼，也要考慮更換 `JWT_SECRET`（會讓所有人重新登入）。
- 只有總部 ADMIN 能重置別人的 2FA，店長不行。
- 平板 App 沒有「修改密碼」功能，只有網頁後台有。
- 目前不支援 `TOTP_ENC_KEY` 輪替。
- 尚未在真實平板上實測；網頁流程已用瀏覽器自動化測試驗證。
