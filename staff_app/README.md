# 洗車系統 平板操作台（staff_app）

店內 Android 平板橫向使用的現場操作台 Flutter App，支援繁體中文介面、螢幕常亮與返回鍵退出確認。

## 功能

- **帳號登入**：支援 `STAFF`、`MANAGER`、`ADMIN` 後台帳號登入（含兩步驟驗證 TOTP）
- **現場開單與收款**：建立現場單並收現金、計算金額、拍攝／管理訂單照片，以及查看歷史訂單與當日收款統計
- **佇列與線上預約**：處理現場佇列與線上預約（含店家取消預約，需連線），透過 SSE（`GET /api/staff/events`）接收即時變動與新預約提示音（斷線時改為每 20 秒輪詢）
- **員工與會員對應**：切換操作人並驗證 PIN 碼，輸入車牌或電話查詢對應會員與優惠券
- **斷網暫存**：離線時先將訂單暫存在平板，恢復連線後自動補送
- **App 內更新**：Android release 版啟動時、從背景回到前景時與每 3 小時自動檢查更新

## 需求環境

- Flutter `3.47.9`（stable）
- Dart SDK `^3.13.7`
- Java `17`（Temurin）與 Android SDK（目標架構 `android-arm64`）

## 設定

### 編譯／執行參數（`--dart-define`）

定義於 `lib/config.dart`，網址的預設值請直接看該檔：

| 變數 | 預設值 | 說明 |
| --- | --- | --- |
| `API_BASE_URL` | 見 `lib/config.dart` | 後端 API 位址 |
| `UPDATE_BASE_URL` | 見 `lib/config.dart` | 更新檔（`latest.json` 與 APK）位址 |
| `MOCK_STAFF` | `false` | 設為 `true` 時使用記憶體模擬資料（不連後端） |

### Release 簽名金鑰

Release APK 需使用同一把簽名金鑰，平板才能直接覆蓋安裝並保留本機資料（`key.properties` 與 `*.jks` 皆不納入版控）：

- **本機建置**：於 `android/key.properties` 設定 `storePassword`、`keyPassword`、`keyAlias`、`storeFile`。若缺少此檔，本機 release build 會退回使用 debug 金鑰。
- **GitHub Actions**：於 Repository Secrets 設定 `STAFF_KEYSTORE_BASE64` 與 `STAFF_KEYSTORE_PASSWORD`（未設定時建置會直接失敗）。

## 執行、測試與建置

```bash
cd staff_app
flutter pub get

# 執行
flutter run                                                 # 連線預設 API
flutter run --dart-define=MOCK_STAFF=true                   # 使用記憶體模擬資料
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8081/api  # 模擬器連本機後端

# 靜態分析與測試
flutter analyze --no-fatal-infos
flutter test

# 建置 Release APK（arm64）
flutter build apk --release --target-platform android-arm64
# 產出：build/app/outputs/flutter-apk/app-release.apk
```

## App 更新機制

### CI 自動建置與發布（`.github/workflows/staff-app.yml`）

- 推送 `staff_app/**` 或 `.github/workflows/staff-app.yml`（或手動觸發 `workflow_dispatch`）時，會執行 `flutter analyze`、`flutter test` 與 `arm64` release APK 建置，並將 APK 與 `latest.json` 上傳為 GitHub Actions Artifact（保留 14 天）。
- `versionCode` 由 CI 自動設為 `1000 + GITHUB_RUN_NUMBER`，無須手動修改 `pubspec.yaml`；`latest.json` 預設包含 `"force": true`。
- 推送至 `dev` 分支會由 self-hosted runner 發布至測試環境；推送至 `main` 分支會上傳至正式環境；其他分支只建置，不發布。兩者皆會先上傳 APK 再替換 `latest.json`，並僅保留最新 3 個 APK。

### 平板端更新流程

- 僅在 Android release 版啟用（`flutter run` 開發模式不會觸發檢查）。
- App 啟動、從背景切回前景及每 3 小時會向 `<UPDATE_BASE_URL>/latest.json` 檢查一次。
- 當伺服器 `versionCode` 大於目前版本時會跳出更新視窗（`force` 為 `true` 時為強制更新，無法關閉）。
- 點擊「立即更新」下載 APK 後，透過 `FileProvider` 與 `REQUEST_INSTALL_PACKAGES` 權限開啟系統安裝畫面（首次使用需在系統設定允許「安裝不明應用程式」）。
