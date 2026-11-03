import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:staff_app/api/api_client.dart';
import 'package:staff_app/providers/auth_provider.dart';
import 'package:staff_app/providers/session_store.dart';
import 'package:staff_app/screens/login_screen.dart';

class _FakeAdapter implements HttpClientAdapter {
  _FakeAdapter(this.status, this.body);
  final int status;
  final Map<String, dynamic> body;

  @override
  Future<ResponseBody> fetch(RequestOptions options,
      Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    return ResponseBody.fromString(jsonEncode(body), status, headers: {
      Headers.contentTypeHeader: ['application/json; charset=utf-8'],
    });
  }

  @override
  void close({bool force = false}) {}
}

AuthProvider _auth(int status, Map<String, dynamic> body) {
  final dio = Dio()..httpClientAdapter = _FakeAdapter(status, body);
  return AuthProvider(ApiClient(dio: dio, baseUrl: 'http://test'), MemorySessionStore());
}

Widget _host(AuthProvider auth) => ChangeNotifierProvider.value(
      value: auth,
      child: const MaterialApp(home: LoginScreen()),
    );

Future<void> _fillAndSubmit(WidgetTester t) async {
  await t.enterText(find.byKey(const Key('login-username')), 'staff1');
  await t.enterText(find.byKey(const Key('login-password')), 'wrong');
  await t.tap(find.byKey(const Key('login-submit')));
  await t.pumpAndSettle();
}

void main() {
  testWidgets('登入失敗顯示後端 message', (tester) async {
    final auth = _auth(400, {'code': 400, 'message': '帳號或密碼錯誤', 'data': null});
    await tester.pumpWidget(_host(auth));
    await _fillAndSubmit(tester);
    expect(find.text('帳號或密碼錯誤'), findsOneWidget);
    expect(auth.status, isNot(AuthStatus.loggedIn));
  });

  testWidgets('非 STAFF/ADMIN 角色不得登入', (tester) async {
    final auth = _auth(200, {
      'code': 200,
      'message': 'success',
      'data': {'token': 'x', 'tokenType': 'Bearer', 'userId': 1, 'username': 'e', 'role': 'EMPLOYEE'},
    });
    await tester.pumpWidget(_host(auth));
    await _fillAndSubmit(tester);
    expect(find.text('此帳號沒有現場操作權限'), findsOneWidget);
  });

  testWidgets('空白欄位提示輸入', (tester) async {
    await tester.pumpWidget(_host(_auth(200, {})));
    await tester.tap(find.byKey(const Key('login-submit')));
    await tester.pump();
    expect(find.text('請輸入帳號與密碼'), findsOneWidget);
  });

  test('JWT 過期判斷', () {
    String jwt(int exp) {
      String enc(Map m) => base64Url.encode(utf8.encode(jsonEncode(m))).replaceAll('=', '');
      return '${enc({'alg': 'HS256'})}.${enc({'exp': exp})}.sig';
    }

    final now = DateTime.fromMillisecondsSinceEpoch(1000 * 1000);
    expect(AuthProvider.isExpired(jwt(2000), now: now), isFalse);
    expect(AuthProvider.isExpired(jwt(500), now: now), isTrue);
    expect(AuthProvider.isExpired('garbage', now: now), isTrue);
  });
}
