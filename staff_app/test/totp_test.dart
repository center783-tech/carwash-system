import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:staff_app/api/api_client.dart';
import 'package:staff_app/api/totp_api.dart';
import 'package:staff_app/providers/auth_provider.dart';
import 'package:staff_app/providers/session_store.dart';
import 'package:staff_app/screens/login_screen.dart';
import 'package:staff_app/screens/totp_setup_screen.dart';

typedef _Handler = (int, Map<String, dynamic>) Function(RequestOptions o);

/// 依路徑回應的假後端，並記下每次呼叫的 body 供檢查。
class _RoutingAdapter implements HttpClientAdapter {
  _RoutingAdapter(this.routes);
  final Map<String, _Handler> routes;
  final List<RequestOptions> calls = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    calls.add(options);
    final handler = routes[options.path];
    final (status, body) = handler == null
        ? (404, {'code': 404, 'message': '找不到', 'data': null})
        : handler(options);
    return ResponseBody.fromString(
      jsonEncode(body),
      status,
      headers: {
        Headers.contentTypeHeader: ['application/json; charset=utf-8'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

Map<String, dynamic> _ok(Object? data) => {
  'code': 200,
  'message': 'success',
  'data': data,
};
Map<String, dynamic> _err(int code, String m) => {
  'code': code,
  'message': m,
  'data': null,
};

Map<String, dynamic> _session(String role, {bool setupRequired = false}) => {
  'token': 'tok',
  'tokenType': 'Bearer',
  'userId': 1,
  'username': 'boss',
  'role': role,
  'branchId': null,
  if (setupRequired) 'totpSetupRequired': true,
};

Map<String, dynamic> _challenge(String role) => {
  'token': null,
  'tokenType': 'Bearer',
  'userId': 1,
  'username': 'boss',
  'role': role,
  'status': 'TOTP_REQUIRED',
  'challengeToken': 'chal',
};

AuthProvider _auth(_RoutingAdapter adapter) {
  final dio = Dio()..httpClientAdapter = adapter;
  return AuthProvider(
    ApiClient(dio: dio, baseUrl: 'http://test'),
    MemorySessionStore(),
  );
}

Widget _loginHost(AuthProvider auth) => ChangeNotifierProvider.value(
  value: auth,
  child: const MaterialApp(home: LoginScreen()),
);

Future<void> _passwordStep(WidgetTester t) async {
  await t.enterText(find.byKey(const Key('login-username')), 'boss');
  await t.enterText(find.byKey(const Key('login-password')), 'pw');
  await t.tap(find.byKey(const Key('login-submit')));
  await t.pumpAndSettle();
}

void main() {
  group('登入第二步', () {
    testWidgets('已啟用 2FA：帳密正確後出現驗證碼畫面，沒有正式登入', (tester) async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
        }),
      );
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);

      expect(find.byKey(const Key('totp-code')), findsOneWidget);
      expect(find.byKey(const Key('login-password')), findsNothing);
      expect(auth.status, isNot(AuthStatus.loggedIn));
      expect(auth.totpPending, isTrue);
    });

    testWidgets('輸入正確驗證碼完成登入，並送出 challengeToken', (tester) async {
      final adapter = _RoutingAdapter({
        '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
        '/admin/totp/verify': (_) => (200, _ok(_session('ADMIN'))),
        '/branches': (_) => (200, _ok([])),
      });
      final auth = _auth(adapter);
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);

      // 少於 6 碼時按鈕不能按
      await tester.enterText(find.byKey(const Key('totp-code')), '123');
      await tester.pump();
      expect(
        tester
            .widget<FilledButton>(find.byKey(const Key('totp-submit')))
            .onPressed,
        isNull,
      );

      await tester.enterText(find.byKey(const Key('totp-code')), '123456');
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-submit')));
      await tester.pumpAndSettle();

      final verify = adapter.calls.firstWhere(
        (c) => c.path == '/admin/totp/verify',
      );
      expect(verify.data, {'challengeToken': 'chal', 'code': '123456'});
      expect(auth.status, AuthStatus.loggedIn);
      expect(auth.totpPending, isFalse);
      expect(auth.canSetupTotp, isTrue);
    });

    testWidgets('驗證碼錯誤顯示後端訊息並留在驗證碼畫面', (tester) async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
          '/admin/totp/verify': (_) => (400, _err(400, '驗證碼錯誤或已過期')),
        }),
      );
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);
      await tester.enterText(find.byKey(const Key('totp-code')), '000000');
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-submit')));
      await tester.pumpAndSettle();

      expect(find.text('驗證碼錯誤或已過期'), findsOneWidget);
      expect(auth.status, isNot(AuthStatus.loggedIn));
      expect(auth.totpPending, isTrue);
    });

    testWidgets('被鎖定時顯示剩餘時間', (tester) async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
          '/admin/totp/verify': (_) => (400, _err(400, '驗證失敗次數過多，請 15 分鐘後再試')),
        }),
      );
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);
      await tester.enterText(find.byKey(const Key('totp-code')), '111111');
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-submit')));
      await tester.pumpAndSettle();

      expect(find.textContaining('15 分鐘'), findsOneWidget);
    });

    testWidgets('可切換成備用碼登入', (tester) async {
      final adapter = _RoutingAdapter({
        '/admin/login': (_) => (200, _ok(_challenge('MANAGER'))),
        '/admin/totp/verify': (_) => (200, _ok(_session('MANAGER'))),
        '/branches': (_) => (200, _ok([])),
      });
      final auth = _auth(adapter);
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);

      await tester.tap(find.byKey(const Key('totp-toggle-backup')));
      await tester.pump();
      await tester.enterText(find.byKey(const Key('totp-code')), 'ABCDE-FGHJK');
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-submit')));
      await tester.pumpAndSettle();

      expect(
        adapter.calls.firstWhere((c) => c.path == '/admin/totp/verify').data,
        {'challengeToken': 'chal', 'code': 'ABCDE-FGHJK'},
      );
      expect(auth.status, AuthStatus.loggedIn);
    });

    testWidgets('登入逾時（challengeToken 過期）回到帳密畫面', (tester) async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
          '/admin/totp/verify': (_) => (400, _err(400, '登入已逾時，請重新登入')),
        }),
      );
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);
      await tester.enterText(find.byKey(const Key('totp-code')), '123456');
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-submit')));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('login-password')), findsOneWidget);
      expect(auth.totpPending, isFalse);
    });

    testWidgets('返回會放棄第二步', (tester) async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_challenge('ADMIN'))),
        }),
      );
      await tester.pumpWidget(_loginHost(auth));
      await _passwordStep(tester);
      await tester.tap(find.byKey(const Key('totp-back')));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('login-password')), findsOneWidget);
      expect(auth.totpPending, isFalse);
    });

    test('未啟用 2FA 的登入行為不變', () async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) => (200, _ok(_session('STAFF'))),
          '/branches': (_) => (200, _ok([])),
        }),
      );
      expect(await auth.login('s', 'pw'), isNull);
      expect(auth.status, AuthStatus.loggedIn);
      expect(auth.totpPending, isFalse);
      expect(auth.totpSetupRequired, isFalse);
      // 現場共用的 STAFF 帳號不開放在平板設定 2FA
      expect(auth.canSetupTotp, isFalse);
    });

    test('強制設定時登入後標記需要設定', () async {
      final auth = _auth(
        _RoutingAdapter({
          '/admin/login': (_) =>
              (200, _ok(_session('ADMIN', setupRequired: true))),
          '/branches': (_) => (200, _ok([])),
        }),
      );
      expect(await auth.login('boss', 'pw'), isNull);
      expect(auth.totpSetupRequired, isTrue);
      await auth.markTotpSetupDone();
      expect(auth.totpSetupRequired, isFalse);
    });
  });

  group('設定畫面', () {
    // 1x1 透明 PNG
    const png =
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==';

    Widget host(
      _RoutingAdapter adapter,
      AuthProvider auth, {
      bool forced = false,
    }) {
      final client = ApiClient(
        dio: Dio()..httpClientAdapter = adapter,
        baseUrl: 'http://test',
      );
      return MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: auth),
          Provider<TotpApi>.value(value: TotpApi(client)),
        ],
        child: MaterialApp(home: TotpSetupScreen(forced: forced)),
      );
    }

    testWidgets('掃 QR → 輸入驗證碼啟用 → 顯示備用碼，勾選保存後才能完成', (tester) async {
      final adapter = _RoutingAdapter({
        '/admin/totp/status': (_) => (
          200,
          _ok({'enabled': false, 'required': true, 'backupCodesRemaining': 0}),
        ),
        '/admin/totp/setup': (_) => (
          200,
          _ok({
            'otpauthUri': 'otpauth://x',
            'qrCodeBase64': png,
            'secret': 'ABCDEFGH',
          }),
        ),
        '/admin/totp/enable': (_) => (
          200,
          _ok({
            'backupCodes': ['AAAAA-BBBBB', 'CCCCC-DDDDD'],
          }),
        ),
        '/admin/login': (_) =>
            (200, _ok(_session('ADMIN', setupRequired: true))),
        '/branches': (_) => (200, _ok([])),
      });
      final auth = _auth(adapter);
      await tester.runAsync(() => auth.login('boss', 'pw'));
      await tester.pumpWidget(host(adapter, auth, forced: true));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('totp-start')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('totp-qr')), findsOneWidget);
      expect(find.text('ABCDEFGH'), findsOneWidget);

      await tester.enterText(
        find.byKey(const Key('totp-enable-code')),
        '654321',
      );
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-enable')));
      await tester.pumpAndSettle();

      expect(
        adapter.calls.firstWhere((c) => c.path == '/admin/totp/enable').data,
        {'code': '654321'},
      );
      expect(find.text('AAAAA-BBBBB'), findsOneWidget);
      // 沒勾「已保存」不能按完成
      expect(
        tester
            .widget<FilledButton>(find.byKey(const Key('totp-done')))
            .onPressed,
        isNull,
      );
      await tester.tap(find.byKey(const Key('totp-saved')));
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-done')));
      await tester.pumpAndSettle();
      expect(auth.totpSetupRequired, isFalse);
    });

    testWidgets('已啟用且被政策要求時不能關閉，只能重新產生備用碼', (tester) async {
      final adapter = _RoutingAdapter({
        '/admin/totp/status': (_) => (
          200,
          _ok({'enabled': true, 'required': true, 'backupCodesRemaining': 7}),
        ),
      });
      final auth = _auth(adapter);
      await tester.pumpWidget(host(adapter, auth));
      await tester.pumpAndSettle();

      expect(find.text('剩餘備用碼：7 組'), findsOneWidget);
      expect(find.byKey(const Key('totp-disable')), findsNothing);
      expect(find.byKey(const Key('totp-regenerate')), findsOneWidget);
    });

    testWidgets('錯誤驗證碼顯示後端訊息', (tester) async {
      final adapter = _RoutingAdapter({
        '/admin/totp/status': (_) => (
          200,
          _ok({'enabled': false, 'required': false, 'backupCodesRemaining': 0}),
        ),
        '/admin/totp/setup': (_) => (
          200,
          _ok({
            'otpauthUri': 'otpauth://x',
            'qrCodeBase64': png,
            'secret': 'ABCDEFGH',
          }),
        ),
        '/admin/totp/enable': (_) => (400, _err(400, '驗證碼錯誤或已過期')),
      });
      final auth = _auth(adapter);
      await tester.pumpWidget(host(adapter, auth));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('totp-start')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const Key('totp-enable-code')),
        '000000',
      );
      await tester.pump();
      await tester.tap(find.byKey(const Key('totp-enable')));
      await tester.pumpAndSettle();

      expect(find.text('驗證碼錯誤或已過期'), findsOneWidget);
      expect(find.byKey(const Key('totp-qr')), findsOneWidget);
    });
  });
}
