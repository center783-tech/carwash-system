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
  static const branchIdKey = 'branch_id';
  static const branchNameKey = 'branch_name';

  final ApiClient _api;
  final SessionStore _store;

  /// 「記住帳號」只存帳號，不存密碼；登出後仍保留。
  static const rememberedKey = 'remembered_username';

  AuthStatus status = AuthStatus.unknown;
  String? username;
  String? rememberedUsername;

  /// 帳號所屬分店；後端依帳號決定分店（總部帳號沒有分店時用總店），平板不用另外帶參數。
  int? branchId;
  String? branchName;

  /// 啟動時還原未過期的 token。
  Future<void> restore() async {
    rememberedUsername = await _store.read(rememberedKey);
    final token = await _store.read(tokenKey);
    if (token != null && !isExpired(token)) {
      _api.token = token;
      username = await _store.read(usernameKey);
      branchId = int.tryParse(await _store.read(branchIdKey) ?? '');
      branchName = await _store.read(branchNameKey);
      status = AuthStatus.loggedIn;
    } else {
      await _store.delete(tokenKey);
      status = AuthStatus.loggedOut;
    }
    notifyListeners();
  }

  /// 成功回傳 null，失敗回傳要顯示的錯誤訊息。
  Future<String?> login(String user, String password,
      {bool remember = false}) async {
    try {
      final data = await _api.post('/admin/login',
          data: {'username': user, 'password': password}, noAuth: true)
          as Map<String, dynamic>;
      final role = data['role'] as String?;
      if (role != 'STAFF' && role != 'ADMIN' && role != 'MANAGER') {
        return '此帳號沒有現場操作權限';
      }
      final token = data['token'] as String;
      await _store.write(tokenKey, token);
      await _store.write(usernameKey, data['username'] as String? ?? user);
      // 只有登入成功才更新記住的帳號。
      if (remember) {
        await _store.write(rememberedKey, user);
        rememberedUsername = user;
      } else {
        await _store.delete(rememberedKey);
        rememberedUsername = null;
      }
      _api.token = token;
      username = data['username'] as String? ?? user;
      branchId = (data['branchId'] as num?)?.toInt();
      branchName = null;
      if (branchId != null) {
        await _store.write(branchIdKey, '$branchId');
      } else {
        await _store.delete(branchIdKey);
      }
      await _store.delete(branchNameKey);
      status = AuthStatus.loggedIn;
      notifyListeners();
      _refreshBranchName(); // 取得分店名稱只是顯示用，不等它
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
    branchId = null;
    branchName = null;
    await _store.delete(tokenKey);
    await _store.delete(branchIdKey);
    await _store.delete(branchNameKey);
    status = AuthStatus.loggedOut;
    notifyListeners();
  }

  /// 向後端取分店清單找出自己的分店名稱（沒有分店的總部帳號當總店）；失敗就不顯示，不影響操作。
  Future<void> _refreshBranchName() async {
    try {
      final list = await _api.get('/branches');
      if (list is! List) return;
      final id = branchId ?? 1;
      for (final b in list) {
        if (b is Map && (b['id'] as num?)?.toInt() == id) {
          branchName = b['name'] as String?;
          if (branchName != null) await _store.write(branchNameKey, branchName!);
          notifyListeners();
          return;
        }
      }
    } catch (_) {
      // 只是顯示用
    }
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
