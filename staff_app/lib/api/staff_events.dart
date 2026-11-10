import 'dart:async';
import 'dart:convert';

import 'package:dio/dio.dart';

import 'api_client.dart';

/// 後端 /api/staff/events 的即時推播（Server-Sent Events）。
///
/// 線上預約、付款或現場單一有變動，後端就送一筆 `change` 事件，收到後呼叫 [onChange]
/// 讓操作台立刻重新載入，不用等下一次輪詢。斷線會自動重連（2 秒起跳，最多 30 秒）；
/// 推播不通時操作台仍會照原本的輪詢更新，所以這裡失敗不影響使用。
class StaffEvents {
  StaffEvents(this._client);

  final ApiClient _client;

  /// 收到 `ready`（剛連上）或 `change` 事件時呼叫。
  void Function()? onChange;

  /// 連線狀態改變時呼叫。
  void Function(bool connected)? onStatus;

  bool get connected => _connected;
  bool _connected = false;
  bool _running = false;
  CancelToken? _cancel;

  void start() {
    if (_running) return;
    _running = true;
    unawaited(_loop());
  }

  void stop() {
    _running = false;
    _cancel?.cancel();
    _setConnected(false);
  }

  Future<void> _loop() async {
    var delay = const Duration(seconds: 2);
    while (_running) {
      try {
        _cancel = CancelToken();
        final res = await _client.dio.get<ResponseBody>(
          '/staff/events',
          cancelToken: _cancel,
          options: Options(
            responseType: ResponseType.stream,
            headers: {'Accept': 'text/event-stream'},
            // 後端每 25 秒送一次心跳，超過 70 秒沒收到東西就當作斷線重連
            receiveTimeout: const Duration(seconds: 70),
          ),
        );
        delay = const Duration(seconds: 2);
        await _read(res.data!.stream);
      } catch (_) {
        // 斷線、逾時、401 等都在這裡；401 會由 ApiClient 觸發登出
      }
      _setConnected(false);
      if (!_running) break;
      await Future<void>.delayed(delay);
      delay = delay * 2 > const Duration(seconds: 30)
          ? const Duration(seconds: 30)
          : delay * 2;
    }
  }

  Future<void> _read(Stream<List<int>> stream) async {
    String? event;
    await for (final line in stream
        .cast<List<int>>()
        .transform(utf8.decoder)
        .transform(const LineSplitter())) {
      if (!_running) return;
      if (line.isEmpty) {
        // 空行代表一筆事件結束
        if (event == 'ready') _setConnected(true);
        if (event == 'ready' || event == 'change') onChange?.call();
        event = null;
      } else if (line.startsWith('event:')) {
        event = line.substring(6).trim();
      }
      // data: 只是「哪一類資料變了」，操作台一律整批重新載入，不需要解析；
      // 以 ':' 開頭的是心跳註解，忽略即可
    }
  }

  void _setConnected(bool v) {
    if (_connected == v) return;
    _connected = v;
    onStatus?.call(v);
  }
}
