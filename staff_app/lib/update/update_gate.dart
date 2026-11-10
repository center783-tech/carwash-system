import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import '../config.dart';
import 'app_updater.dart';

/// 開啟 App、從背景回來、以及每隔一段時間檢查新版；
/// 有新版就跳出更新視窗，強制更新時不能關掉，只能按「立即更新」。
class UpdateGate extends StatefulWidget {
  const UpdateGate({
    super.key,
    required this.child,
    this.updater,
    this.enabled,
  });

  final Widget child;
  final AppUpdater? updater;

  /// 預設只在 Android 正式版（release）檢查，開發時用 flutter run 不會一直被要求更新。
  final bool? enabled;

  @override
  State<UpdateGate> createState() => _UpdateGateState();
}

class _UpdateGateState extends State<UpdateGate> with WidgetsBindingObserver {
  late final AppUpdater _updater = widget.updater ?? AppUpdater();
  Timer? _timer;
  bool _busy = false;

  bool get _enabled =>
      widget.enabled ??
      (kReleaseMode && defaultTargetPlatform == TargetPlatform.android);

  @override
  void initState() {
    super.initState();
    if (!_enabled) return;
    WidgetsBinding.instance.addObserver(this);
    _timer = Timer.periodic(AppConfig.updateCheckInterval, (_) => _check());
    WidgetsBinding.instance.addPostFrameCallback((_) => _check());
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _check();
  }

  Future<void> _check() async {
    if (_busy || !mounted) return;
    _busy = true;
    try {
      final info = await _updater.check();
      if (info == null || !mounted) return;
      await showDialog<void>(
        context: context,
        barrierDismissible: !info.force,
        builder: (_) => _UpdateDialog(info: info, updater: _updater),
      );
    } finally {
      _busy = false;
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}

class _UpdateDialog extends StatefulWidget {
  const _UpdateDialog({required this.info, required this.updater});

  final UpdateInfo info;
  final AppUpdater updater;

  @override
  State<_UpdateDialog> createState() => _UpdateDialogState();
}

class _UpdateDialogState extends State<_UpdateDialog> {
  double? _progress;
  String? _message;

  bool get _downloading => _progress != null;

  Future<void> _update() async {
    setState(() {
      _progress = 0;
      _message = null;
    });
    try {
      final r = await widget.updater.downloadAndInstall(
        widget.info,
        onProgress: (p) {
          if (mounted) setState(() => _progress = p);
        },
      );
      if (!mounted) return;
      setState(() {
        _progress = null;
        _message = r == InstallResult.needPermission
            ? '請在設定中允許「安裝不明應用程式」，返回後再按一次「立即更新」。'
            : '請在安裝畫面按「安裝」。若取消了安裝，可再按一次「立即更新」。';
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _progress = null;
        _message = '下載失敗，請確認網路後再試一次。';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final info = widget.info;
    return PopScope(
      canPop: !info.force,
      child: AlertDialog(
        title: const Text('有新版本'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              info.force
                  ? '新版本 ${info.versionName} 已發佈，需要更新後才能繼續使用。'
                  : '新版本 ${info.versionName} 已發佈，是否現在更新？',
            ),
            if (_downloading) ...[
              const SizedBox(height: 16),
              LinearProgressIndicator(value: _progress),
              const SizedBox(height: 4),
              Text('下載中 ${(_progress! * 100).toStringAsFixed(0)}%'),
            ],
            if (_message != null) ...[
              const SizedBox(height: 12),
              Text(_message!),
            ],
          ],
        ),
        actions: [
          if (!info.force)
            TextButton(
              onPressed: _downloading ? null : () => Navigator.pop(context),
              child: const Text('稍後'),
            ),
          FilledButton(
            key: const Key('update-now'),
            onPressed: _downloading ? null : _update,
            child: const Text('立即更新'),
          ),
        ],
      ),
    );
  }
}
