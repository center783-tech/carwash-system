import 'api_client.dart';

/// 兩步驟驗證（TOTP）設定相關的 API；登入第二步在 AuthProvider。
class TotpApi {
  TotpApi(this._client);
  final ApiClient _client;

  Future<TotpStatus> status() async => TotpStatus.fromJson(
    await _client.get('/admin/totp/status') as Map<String, dynamic>,
  );

  Future<TotpSetup> setup() async => TotpSetup.fromJson(
    await _client.post('/admin/totp/setup') as Map<String, dynamic>,
  );

  /// 回傳 10 組備用碼，只會顯示這一次。
  Future<List<String>> enable(String code) async {
    final data = await _client.post(
      '/admin/totp/enable',
      data: {'code': code},
    ) as Map<String, dynamic>;
    return (data['backupCodes'] as List).cast<String>();
  }

  Future<void> disable(String password, String code) async {
    await _client.post(
      '/admin/totp/disable',
      data: {'password': password, 'code': code},
    );
  }

  Future<List<String>> regenerateBackupCodes(
    String password,
    String code,
  ) async {
    final data = await _client.post(
      '/admin/totp/backup-codes/regenerate',
      data: {'password': password, 'code': code},
    ) as Map<String, dynamic>;
    return (data['backupCodes'] as List).cast<String>();
  }
}

class TotpStatus {
  const TotpStatus({
    required this.enabled,
    required this.required,
    required this.backupCodesRemaining,
  });

  final bool enabled;
  final bool required;
  final int backupCodesRemaining;

  factory TotpStatus.fromJson(Map<String, dynamic> j) => TotpStatus(
    enabled: j['enabled'] == true,
    required: j['required'] == true,
    backupCodesRemaining: (j['backupCodesRemaining'] as num?)?.toInt() ?? 0,
  );
}

class TotpSetup {
  const TotpSetup({required this.qrCodeBase64, required this.secret});

  /// 後端產生的 QR code PNG（Base64，不含 data: 前綴）。
  final String qrCodeBase64;

  /// 純文字密鑰，無法掃描時手動輸入。
  final String secret;

  factory TotpSetup.fromJson(Map<String, dynamic> j) => TotpSetup(
    qrCodeBase64: j['qrCodeBase64'] as String,
    secret: j['secret'] as String,
  );
}
