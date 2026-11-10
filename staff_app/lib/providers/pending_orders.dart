import 'dart:convert';
import 'dart:math';

import '../models/order.dart';
import 'session_store.dart';

/// 斷網時暫存在平板上的現場訂單（客人已付現金），恢復連線後自動補送。
class PendingOrder {
  final NewOrder order;
  final int operatorId;

  /// 上次補送失敗的原因（不是網路問題，例如操作人已被刪除）；null 代表等待補送。
  final String? error;

  const PendingOrder({required this.order, required this.operatorId, this.error});

  String get id => order.clientRequestId!;

  PendingOrder withError(String? error) =>
      PendingOrder(order: order, operatorId: operatorId, error: error);

  Map<String, dynamic> toJson() =>
      {'order': order.toJson(), 'operatorId': operatorId, 'error': error};

  factory PendingOrder.fromJson(Map<String, dynamic> j) => PendingOrder(
        order: NewOrder.fromJson(j['order'] as Map<String, dynamic>),
        operatorId: (j['operatorId'] as num).toInt(),
        error: j['error'] as String?,
      );
}

/// 存在 [SessionStore]（平板的安全儲存區），App 被關掉重開也不會遺失。
class PendingOrderQueue {
  PendingOrderQueue(this._store);

  static const storeKey = 'pending_orders';

  final SessionStore _store;
  List<PendingOrder> _items = [];

  List<PendingOrder> get items => List.unmodifiable(_items);
  bool get isEmpty => _items.isEmpty;

  Future<void> load() async {
    final raw = await _store.read(storeKey);
    if (raw == null || raw.isEmpty) return;
    try {
      _items = [
        for (final e in jsonDecode(raw) as List)
          PendingOrder.fromJson(e as Map<String, dynamic>),
      ];
    } catch (_) {
      // 資料損毀時不要讓操作台打不開；保留原始字串供日後檢查
      await _store.write('${storeKey}_corrupt', raw);
      _items = [];
    }
  }

  Future<void> add(PendingOrder p) async {
    _items = [..._items.where((x) => x.id != p.id), p];
    await _save();
  }

  Future<void> replace(PendingOrder p) async {
    _items = [for (final x in _items) x.id == p.id ? p : x];
    await _save();
  }

  Future<void> remove(String id) async {
    _items = _items.where((x) => x.id != id).toList();
    await _save();
  }

  Future<void> _save() async {
    if (_items.isEmpty) {
      await _store.delete(storeKey);
    } else {
      await _store.write(
          storeKey, jsonEncode([for (final x in _items) x.toJson()]));
    }
  }
}

final _random = Random.secure();

/// 平板端產生的單號（32 碼十六進位），後端用來避免同一張單重複建立。
String newClientRequestId() {
  final b = List<int>.generate(16, (_) => _random.nextInt(256));
  return 'tab-${b.map((x) => x.toRadixString(16).padLeft(2, '0')).join()}';
}
