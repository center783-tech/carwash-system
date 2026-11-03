import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../api/api_client.dart';
import '../api/api_exception.dart';
import 'session_store.dart';

enum AuthStatus { unknown, loggedOut, loggedIn }

class AuthProvider extends ChangeNotifier {
  AuthProvider(this._api, this._store) {
    _api.onUnauthorized = _handleUnauthorized;
  }

  static const tokenKey = 'jwt';
  static const usernameKey = 'username';

  final ApiClient _api;
  final SessionStore _store;

  AuthStatus status = AuthStatus.unknown;
  String? username;

  /// 啟動時還原未過期的 token。
  Future<void> restore() async {
    final token = await _store.read(tokenKey);
    if (token != null && !isExpired(token)) {
      _api.token = token;
      username = await _store.read(usernameKey);
      status = AuthStatus.loggedIn;
    } else {
      await _store.delete(tokenKey);
      status = AuthStatus.loggedOut;
    }
    notifyListeners();
  }

  /// 成功回傳 null，失敗回傳要顯示的錯誤訊息。
  Future<String?> login(String user, String password) async {
    try {
      final data = await _api.post('/admin/login',
          data: {'username': user, 'password': password}, noAuth: true)
          as Map<String, dynamic>;
      final role = data['role'] as String?;
      if (role != 'STAFF' && role != 'ADMIN') {
        return '此帳號沒有現場操作權限';
      }
      final token = data['token'] as String;
      await _store.write(tokenKey, token);
      await _store.write(usernameKey, data['username'] as String? ?? user);
      _api.token = token;
      username = data['username'] as String? ?? user;
      status = AuthStatus.loggedIn;
      notifyListeners();
      return null;
    } on ApiException catch (e) {
      return e.message;
    } catch (_) {
      return '登入失敗，請稍後再試';
    }
  }

  Future<void> logout() async {
    _api.token = null;
    username = null;
    await _store.delete(tokenKey);
    status = AuthStatus.loggedOut;
    notifyListeners();
  }

  void _handleUnauthorized() {
    if (status == AuthStatus.loggedIn) logout();
  }

  /// 解 JWT payload 的 exp；無法解析視為過期。
  @visibleForTesting
  static bool isExpired(String token, {DateTime? now}) {
    try {
      final parts = token.split('.');
      if (parts.length != 3) return true;
      final payload = utf8.decode(base64Url.decode(base64Url.normalize(parts[1])));
      final exp = (jsonDecode(payload) as Map)['exp'];
      if (exp is! num) return false;
      final expiry = DateTime.fromMillisecondsSinceEpoch(exp.toInt() * 1000);
      return !(now ?? DateTime.now()).isBefore(expiry);
    } catch (_) {
      return true;
    }
  }
}
