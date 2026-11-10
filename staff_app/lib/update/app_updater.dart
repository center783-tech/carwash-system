import 'package:dio/dio.dart';
import 'package:flutter/services.dart';

import '../config.dart';

/// 伺服器上的最新版資訊（latest.json，由 GitHub Actions 產生）。
class UpdateInfo {
  final int versionCode;
  final String versionName;

  /// APK 下載網址；latest.json 裡可以只寫檔名，會接在 updateBaseUrl 後面。
  final String apkUrl;

  /// true：一定要更新才能繼續使用。
  final bool force;

  const UpdateInfo({
    required this.versionCode,
    required this.versionName,
    required this.apkUrl,
    this.force = true,
  });

  factory UpdateInfo.fromJson(Map<String, dynamic> json, String baseUrl) {
    final apk = json['apk'] as String;
    return UpdateInfo(
      versionCode: (json['versionCode'] as num).toInt(),
      versionName: json['versionName'] as String? ?? '',
      apkUrl: apk.startsWith('http') ? apk : '$baseUrl/$apk',
      force: json['force'] as bool? ?? true,
    );
  }
}

/// 安裝結果：needPermission 表示要先到設定允許「安裝不明應用程式」。
enum InstallResult { started, needPermission }

/// 原生端（MainActivity）提供的功能，測試時可替換。
abstract class UpdatePlatform {
  Future<int> currentVersionCode();
  Future<String> downloadDir();
  Future<InstallResult> install(String apkPath);
}

class AndroidUpdatePlatform implements UpdatePlatform {
  static const _channel = MethodChannel('carwash/app_update');

  @override
  Future<int> currentVersionCode() async =>
      (await _channel.invokeMethod<int>('versionCode'))!;

  @override
  Future<String> downloadDir() async =>
      (await _channel.invokeMethod<String>('downloadDir'))!;

  @override
  Future<InstallResult> install(String apkPath) async {
    final r = await _channel.invokeMethod<String>('install', {'path': apkPath});
    return r == 'needPermission'
        ? InstallResult.needPermission
        : InstallResult.started;
  }
}

/// 檢查新版、下載 APK、交給 Android 安裝程式。
class AppUpdater {
  AppUpdater({Dio? dio, UpdatePlatform? platform, String? baseUrl})
    : _dio =
          dio ??
          Dio(
            BaseOptions(
              connectTimeout: const Duration(seconds: 10),
              receiveTimeout: const Duration(minutes: 5),
            ),
          ),
      _platform = platform ?? AndroidUpdatePlatform(),
      _baseUrl = baseUrl ?? AppConfig.updateBaseUrl;

  final Dio _dio;
  final UpdatePlatform _platform;
  final String _baseUrl;

  /// 有比目前新的版本就回傳；沒有新版或連不到伺服器回傳 null（不影響操作）。
  Future<UpdateInfo?> check() async {
    try {
      final res = await _dio.get<Map<String, dynamic>>(
        '$_baseUrl/latest.json',
        // 避免拿到快取的舊版資訊
        queryParameters: {'t': DateTime.now().millisecondsSinceEpoch},
      );
      final info = UpdateInfo.fromJson(res.data!, _baseUrl);
      final current = await _platform.currentVersionCode();
      return info.versionCode > current ? info : null;
    } catch (_) {
      return null;
    }
  }

  /// 下載 APK 並開啟安裝畫面；onProgress 給 0~1。
  Future<InstallResult> downloadAndInstall(
    UpdateInfo info, {
    void Function(double progress)? onProgress,
  }) async {
    final dir = await _platform.downloadDir();
    final path = '$dir/carwash-staff-${info.versionCode}.apk';
    await _dio.download(
      info.apkUrl,
      path,
      onReceiveProgress: (got, total) {
        if (total > 0) onProgress?.call(got / total);
      },
    );
    return _platform.install(path);
  }
}
