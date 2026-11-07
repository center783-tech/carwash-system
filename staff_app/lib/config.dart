/// 可用 --dart-define 覆寫，例如：
///   flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080/api
class AppConfig {
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'https://gta-ch.edwardforce.tw/api',
  );

  /// 預設使用後端 /api/staff/** 真實資料；
  /// 只有離線開發時才用 --dart-define=MOCK_STAFF=true 切到記憶體模擬資料。
  static const bool useMockStaff = bool.fromEnvironment(
    'MOCK_STAFF',
    defaultValue: false,
  );

  static const Duration refreshInterval = Duration(seconds: 20);
}
