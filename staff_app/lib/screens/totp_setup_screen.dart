import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../api/api_exception.dart';
import '../api/totp_api.dart';
import '../providers/auth_provider.dart';
import '../theme.dart';

/// 兩步驟驗證設定（Google Authenticator）：掃 QR → 輸入第一組驗證碼啟用 → 抄下備用碼。
/// 已啟用時可重新產生備用碼或關閉。密鑰與備用碼只存在這個畫面的記憶體，不寫入儲存空間、不輸出到 log。
class TotpSetupScreen extends StatefulWidget {
  /// forced＝系統要求必須先設定：不能返回，完成後才進操作台。
  const TotpSetupScreen({super.key, this.forced = false});

  final bool forced;

  @override
  State<TotpSetupScreen> createState() => _TotpSetupScreenState();
}

class _TotpSetupScreenState extends State<TotpSetupScreen> {
  final _code = TextEditingController();
  TotpStatus? _status;
  TotpSetup? _setup;
  List<String> _backupCodes = const [];
  bool _saved = false;
  bool _busy = false;
  String? _error;

  TotpApi get _api => context.read<TotpApi>();

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action();
    } on ApiException catch (e) {
      _error = e.message;
    } catch (_) {
      _error = '操作失敗，請稍後再試';
    }
    if (mounted) setState(() => _busy = false);
  }

  Future<void> _load() => _run(() async => _status = await _api.status());

  Future<void> _startSetup() => _run(() async {
    _setup = await _api.setup();
    _code.clear();
  });

  Future<void> _enable() => _run(() async {
    final codes = await _api.enable(_code.text.trim());
    _backupCodes = codes;
    _saved = false;
    _setup = null;
    _status = TotpStatus(
      enabled: true,
      required: _status?.required ?? false,
      backupCodesRemaining: codes.length,
    );
    _code.clear();
  });

  Future<void> _finish() async {
    final auth = context.read<AuthProvider>();
    if (widget.forced) {
      // 解除「只能設定」的限制，main.dart 會接著顯示操作台
      await auth.markTotpSetupDone();
      return;
    }
    if (mounted) Navigator.of(context).pop();
  }

  Future<void> _confirmAction({required bool disable}) async {
    final password = TextEditingController();
    final code = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(disable ? '關閉兩步驟驗證' : '重新產生備用碼'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(disable ? '關閉後只用帳號密碼就能登入。' : '舊的備用碼會全部作廢。'),
            const SizedBox(height: 12),
            TextField(
              key: const Key('totp-dialog-password'),
              controller: password,
              obscureText: true,
              decoration: const InputDecoration(labelText: '密碼'),
            ),
            TextField(
              key: const Key('totp-dialog-code'),
              controller: code,
              decoration: const InputDecoration(labelText: '驗證碼（或備用碼）'),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('取消'),
          ),
          FilledButton(
            key: const Key('totp-dialog-confirm'),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('確定'),
          ),
        ],
      ),
    );
    final pw = password.text;
    final c = code.text.trim();
    password.dispose();
    code.dispose();
    if (ok != true) return;
    await _run(() async {
      if (disable) {
        await _api.disable(pw, c);
        _status = TotpStatus(
          enabled: false,
          required: _status?.required ?? false,
          backupCodesRemaining: 0,
        );
      } else {
        _backupCodes = await _api.regenerateBackupCodes(pw, c);
        _saved = false;
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final status = _status;
    return PopScope(
      canPop: !widget.forced,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('帳號安全：兩步驟驗證'),
          automaticallyImplyLeading: !widget.forced,
          actions: [
            if (widget.forced)
              TextButton(
                key: const Key('totp-forced-logout'),
                style: TextButton.styleFrom(foregroundColor: Colors.white),
                onPressed: () => context.read<AuthProvider>().logout(),
                child: const Text('登出'),
              ),
          ],
        ),
        body: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 560),
              child: Card(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      if (widget.forced && status?.enabled != true)
                        const Padding(
                          padding: EdgeInsets.only(bottom: 16),
                          child: Text(
                            '系統要求總部管理員必須啟用兩步驟驗證，完成設定前無法使用操作台。',
                            style: TextStyle(color: AppColors.grey),
                          ),
                        ),
                      if (status == null && _error == null)
                        const Center(child: CircularProgressIndicator()),
                      if (_backupCodes.isNotEmpty)
                        ..._backupCodeSection()
                      else if (_setup != null)
                        ..._setupSection()
                      else if (status != null)
                        ..._statusSection(status),
                      if (_error != null) ...[
                        const SizedBox(height: 14),
                        Text(
                          _error!,
                          key: const Key('totp-error'),
                          style: TextStyle(
                            color: Theme.of(context).colorScheme.error,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  List<Widget> _statusSection(TotpStatus s) {
    if (!s.enabled) {
      return [
        const Text('尚未啟用。啟用前請先在手機安裝 Google Authenticator。'),
        const SizedBox(height: 16),
        FilledButton(
          key: const Key('totp-start'),
          onPressed: _busy ? null : _startSetup,
          child: const Text('開始設定'),
        ),
      ];
    }
    return [
      const Text('已啟用兩步驟驗證', style: TextStyle(fontWeight: FontWeight.w700)),
      const SizedBox(height: 8),
      Text('剩餘備用碼：${s.backupCodesRemaining} 組'),
      const SizedBox(height: 16),
      OutlinedButton(
        key: const Key('totp-regenerate'),
        onPressed: _busy ? null : () => _confirmAction(disable: false),
        child: const Text('重新產生備用碼'),
      ),
      if (!s.required) ...[
        const SizedBox(height: 8),
        OutlinedButton(
          key: const Key('totp-disable'),
          onPressed: _busy ? null : () => _confirmAction(disable: true),
          child: const Text('關閉兩步驟驗證'),
        ),
      ] else
        const Padding(
          padding: EdgeInsets.only(top: 12),
          child: Text(
            '依系統政策不能自行關閉；手機遺失請洽其他總部管理員重置。',
            style: TextStyle(color: AppColors.grey),
          ),
        ),
    ];
  }

  List<Widget> _setupSection() {
    final setup = _setup!;
    return [
      const Text('1. 用手機的驗證器 App 掃描 QR code。'),
      const SizedBox(height: 12),
      Center(
        child: Image.memory(
          base64Decode(setup.qrCodeBase64),
          key: const Key('totp-qr'),
          width: 200,
          height: 200,
          filterQuality: FilterQuality.none,
        ),
      ),
      const SizedBox(height: 12),
      const Text('無法掃描時，改為手動輸入密鑰（類型選「依時間」）：'),
      SelectableText(
        setup.secret,
        key: const Key('totp-secret'),
        style: const TextStyle(
          fontFamily: 'monospace',
          fontSize: 18,
          letterSpacing: 1.5,
        ),
      ),
      const SizedBox(height: 12),
      const Text('2. 輸入 App 上顯示的 6 位數驗證碼：'),
      const SizedBox(height: 8),
      TextField(
        key: const Key('totp-enable-code'),
        controller: _code,
        keyboardType: TextInputType.number,
        maxLength: 6,
        inputFormatters: [FilteringTextInputFormatter.digitsOnly],
        onChanged: (_) => setState(() {}),
        onSubmitted: (_) => _code.text.length == 6 ? _enable() : null,
        decoration: const InputDecoration(labelText: '驗證碼', counterText: ''),
      ),
      const SizedBox(height: 12),
      FilledButton(
        key: const Key('totp-enable'),
        onPressed: _busy || _code.text.length != 6 ? null : _enable,
        child: const Text('啟用'),
      ),
      TextButton(
        onPressed: _busy ? null : () => setState(() => _setup = null),
        child: const Text('取消'),
      ),
    ];
  }

  List<Widget> _backupCodeSection() {
    return [
      const Text('兩步驟驗證已啟用', style: TextStyle(fontWeight: FontWeight.w700)),
      const SizedBox(height: 8),
      const Text(
        '以下備用碼只會顯示這一次。手機遺失或無法取得驗證碼時，每組可登入一次，請截圖或抄下後妥善保管。',
        style: TextStyle(color: AppColors.grey),
      ),
      const SizedBox(height: 12),
      Wrap(
        spacing: 12,
        runSpacing: 8,
        children: [
          for (final c in _backupCodes)
            SelectableText(
              c,
              style: const TextStyle(
                fontFamily: 'monospace',
                fontSize: 20,
                letterSpacing: 1.5,
              ),
            ),
        ],
      ),
      const SizedBox(height: 8),
      CheckboxListTile(
        key: const Key('totp-saved'),
        value: _saved,
        onChanged: (v) => setState(() => _saved = v ?? false),
        controlAffinity: ListTileControlAffinity.leading,
        contentPadding: EdgeInsets.zero,
        title: const Text('我已妥善保存備用碼'),
      ),
      FilledButton(
        key: const Key('totp-done'),
        onPressed: _saved
            ? () {
                setState(() => _backupCodes = const []);
                _finish();
              }
            : null,
        child: const Text('完成'),
      ),
    ];
  }
}
