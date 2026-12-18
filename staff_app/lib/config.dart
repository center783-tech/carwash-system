/// 可用 --dart-define 覆寫，例如：
///   flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080/api
class AppConfig {
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'https://carwash-home.duckdns.org/api',
  );

  /// 預設使用後端 /api/staff/** 真實資料；
  /// 只有離線開發時才用 --dart-define=MOCK_STAFF=true 切到記憶體模擬資料。
  static const bool useMockStaff = bool.fromEnvironment(
    'MOCK_STAFF',
    defaultValue: false,
  );

  static const Duration refreshInterval = Duration(seconds: 20);

  /// App 更新檔位置（latest.json 與 APK），由 GitHub Actions 上傳到家裡伺服器。
  static const String updateBaseUrl = String.fromEnvironment(
    'UPDATE_BASE_URL',
    defaultValue: 'https://carwash-home.duckdns.org/carwash/staff-app',
  );

  /// 開啟後每隔多久再檢查一次新版。
  static const Duration updateCheckInterval = Duration(hours: 3);
}
