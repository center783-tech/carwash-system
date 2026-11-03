/// 可用 --dart-define 覆寫，例如：
///   flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080/api
class AppConfig {
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'https://gta-ch.edwardforce.tw/api',
  );

  /// 後端目前沒有 /api/staff/**，預設用記憶體模擬資料。
  /// 後端上線後以 --dart-define=MOCK_STAFF=false 切到真實端點。
  static const bool useMockStaff = bool.fromEnvironment(
    'MOCK_STAFF',
    defaultValue: true,
  );

  static const Duration refreshInterval = Duration(seconds: 20);
}
