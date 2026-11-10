import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/update/app_updater.dart';
import 'package:staff_app/update/update_gate.dart';

class FakePlatform implements UpdatePlatform {
  FakePlatform(this.versionCode);
  final int versionCode;
  final installed = <String>[];
  InstallResult result = InstallResult.started;

  final dir = Directory.systemTemp.createTempSync('update_test');

  @override
  Future<int> currentVersionCode() async => versionCode;
  @override
  Future<String> downloadDir() async => dir.path;
  @override
  Future<InstallResult> install(String apkPath) async {
    installed.add(apkPath);
    return result;
  }
}

/// latest.json 回傳 [json]；null 表示連不到伺服器。下載 APK 回傳幾個位元組。
Dio fakeServer(Map<String, dynamic>? json) {
  final dio = Dio();
  dio.interceptors.add(
    InterceptorsWrapper(
      onRequest: (o, h) {
        if (json == null) {
          h.reject(
            DioException.connectionError(requestOptions: o, reason: 'offline'),
          );
        } else if (o.responseType == ResponseType.stream) {
          h.resolve(
            Response(
              requestOptions: o,
              data: ResponseBody.fromBytes([1, 2, 3], 200),
              statusCode: 200,
            ),
          );
        } else {
          h.resolve(Response(requestOptions: o, data: json, statusCode: 200));
        }
      },
    ),
  );
  return dio;
}

const _latest = {
  'versionCode': 1005,
  'versionName': '1.0.0 (1005)',
  'apk': 'carwash-staff-1.0.0-1005.apk',
  'force': true,
};

void main() {
  const base = 'https://example.test/staff-app';

  test('伺服器版本比較新才回傳更新資訊，APK 網址接在 base 後面', () async {
    final u = AppUpdater(
      dio: fakeServer(_latest),
      platform: FakePlatform(1004),
      baseUrl: base,
    );
    final info = await u.check();
    expect(info, isNotNull);
    expect(info!.apkUrl, '$base/carwash-staff-1.0.0-1005.apk');
    expect(info.force, isTrue);
  });

  test('已經是最新版或連不到伺服器時不提示', () async {
    expect(
      await AppUpdater(
        dio: fakeServer(_latest),
        platform: FakePlatform(1005),
        baseUrl: base,
      ).check(),
      isNull,
    );
    expect(
      await AppUpdater(
        dio: fakeServer(null),
        platform: FakePlatform(3),
        baseUrl: base,
      ).check(),
      isNull,
    );
  });

  testWidgets('強制更新的視窗不能關掉，按立即更新會下載並開啟安裝畫面', (tester) async {
    final platform = FakePlatform(3);
    final updater = AppUpdater(
      dio: fakeServer(_latest),
      platform: platform,
      baseUrl: base,
    );
    await tester.pumpWidget(
      MaterialApp(
        home: UpdateGate(
          enabled: true,
          updater: updater,
          child: const Scaffold(body: Text('操作台')),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('有新版本'), findsOneWidget);
    expect(find.text('稍後'), findsNothing);

    // 點外面、按返回都關不掉
    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('有新版本'), findsOneWidget);

    // 下載會真的寫檔，要在 runAsync 裡等它完成
    await tester.runAsync(() async {
      await tester.tap(find.byKey(const Key('update-now')));
      for (var i = 0; i < 100 && platform.installed.isEmpty; i++) {
        await Future<void>.delayed(const Duration(milliseconds: 50));
      }
    });
    await tester.pumpAndSettle();
    expect(platform.installed, ['${platform.dir.path}/carwash-staff-1005.apk']);
    expect(File(platform.installed.single).lengthSync(), 3);
    expect(find.textContaining('請在安裝畫面按「安裝」'), findsOneWidget);
    expect(find.text('有新版本'), findsOneWidget);
  });
}
