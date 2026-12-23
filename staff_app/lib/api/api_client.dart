import 'package:dio/dio.dart';

import '../config.dart';
import 'api_exception.dart';

/// 包裝 dio：自動帶 JWT、解開 ApiResponse{code,message,data}、401 通知登出。
class ApiClient {
  ApiClient({Dio? dio, String? baseUrl}) : dio = dio ?? Dio() {
    this.dio.options
      ..baseUrl = baseUrl ?? AppConfig.apiBaseUrl
      ..connectTimeout = const Duration(seconds: 10)
      ..receiveTimeout = const Duration(seconds: 15);
    this.dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        final t = token;
        if (t != null && options.extra['noAuth'] != true) {
          options.headers['Authorization'] = 'Bearer $t';
        }
        handler.next(options);
      },
      onError: (e, handler) {
        if (e.response?.statusCode == 401 &&
            e.requestOptions.extra['noAuth'] != true) {
          onUnauthorized?.call();
        }
        handler.next(e);
      },
    ));
  }

  final Dio dio;
  String? token;
  void Function()? onUnauthorized;

  Future<dynamic> get(String path, {Map<String, dynamic>? query}) =>
      _send('GET', path, query: query);
  Future<dynamic> post(String path, {Object? data, bool noAuth = false}) =>
      _send('POST', path, data: data, noAuth: noAuth);
  Future<dynamic> delete(String path, {Object? data}) =>
      _send('DELETE', path, data: data);
  Future<dynamic> put(String path,
          {Object? data,
          Map<String, dynamic>? query,
          Duration? receiveTimeout}) =>
      _send('PUT', path,
          data: data, query: query, receiveTimeout: receiveTimeout);
  Future<dynamic> patch(String path, {Object? data}) =>
      _send('PATCH', path, data: data);

  Future<dynamic> _send(String method, String path,
      {Object? data,
      Map<String, dynamic>? query,
      bool noAuth = false,
      Duration? receiveTimeout}) async {
    try {
      final res = await dio.request<dynamic>(
        path,
        data: data,
        queryParameters: query,
        options: Options(
            method: method,
            extra: {'noAuth': noAuth},
            receiveTimeout: receiveTimeout),
      );
      return _unwrap(res.data);
    } on DioException catch (e) {
      throw _toException(e);
    }
  }

  dynamic _unwrap(dynamic body) {
    if (body is Map && body.containsKey('code')) {
      final code = (body['code'] as num?)?.toInt() ?? 200;
      if (code != 200) {
        throw ApiException(body['message'] as String? ?? '操作失敗', code);
      }
      return body['data'];
    }
    return body;
  }

  ApiException _toException(DioException e) {
    final body = e.response?.data;
    final status = e.response?.statusCode;
    if (body is Map && body['message'] is String) {
      return ApiException(body['message'] as String, status);
    }
    switch (e.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.receiveTimeout:
      case DioExceptionType.sendTimeout:
        return ApiException('連線逾時，請檢查網路後重試', status, true);
      case DioExceptionType.connectionError:
        return ApiException('無法連線到伺服器，請檢查網路', status, true);
      default:
        // 沒有 HTTP 狀態碼（例如 SocketException）也當成網路問題
        return ApiException(
            status == null ? '網路錯誤' : '伺服器錯誤（$status）', status, status == null);
    }
  }
}
