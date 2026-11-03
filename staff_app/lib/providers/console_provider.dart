import 'dart:async';

import 'package:flutter/foundation.dart';

import '../api/api_exception.dart';
import '../api/staff_api.dart';
import '../config.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/service_item.dart';
import 'session_store.dart';

class ConsoleProvider extends ChangeNotifier {
  ConsoleProvider(this._api, this._store, {bool autoRefresh = true}) {
    if (autoRefresh) {
      _timer = Timer.periodic(AppConfig.refreshInterval, (_) => refresh());
    }
  }

  static const operatorKey = 'operator_id';

  final StaffApi _api;
  final SessionStore _store;
  Timer? _timer;
  bool _disposed = false;
  bool _refreshing = false;

  List<Employee> employees = const [];
  List<ServiceItem> services = const [];
  List<Order> orders = const [];
  int? operatorId;
  bool initialLoading = true;
  String? queueError;
  final Set<int> busyOrderIds = {};

  Future<void> init() async {
    final saved = await _store.read(operatorKey);
    operatorId = int.tryParse(saved ?? '');
    try {
      final r = await Future.wait([_api.listEmployees(), _api.listServices()]);
      employees = r[0] as List<Employee>;
      services = r[1] as List<ServiceItem>;
      if (operatorId != null && !employees.any((e) => e.id == operatorId)) {
        operatorId = null;
      }
    } on ApiException catch (e) {
      queueError = e.message;
    }
    await refresh();
    initialLoading = false;
    _notify();
  }

  Future<void> setOperator(int? id) async {
    operatorId = id;
    if (id == null) {
      await _store.delete(operatorKey);
    } else {
      await _store.write(operatorKey, '$id');
    }
    _notify();
  }

  Future<void> refresh() async {
    if (_refreshing) return;
    _refreshing = true;
    try {
      orders = await _api.todayOrders();
      queueError = null;
    } on ApiException catch (e) {
      queueError = e.message;
    } finally {
      _refreshing = false;
      _notify();
    }
  }

  /// 推進訂單狀態；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> advance(Order order) async {
    final next = order.status.next;
    if (next == null) return null;
    final op = operatorId;
    if (op == null) return '請先選擇操作人';
    if (!busyOrderIds.add(order.id)) return null;
    _notify();
    try {
      await _api.updateStatus(order.id, next, op);
      await refresh();
      return null;
    } on ApiException catch (e) {
      return e.message;
    } finally {
      busyOrderIds.remove(order.id);
      _notify();
    }
  }

  /// 建單後收款；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> createAndPay(NewOrder o) async {
    final op = operatorId;
    if (op == null) return '請先選擇操作人';
    // 上次建單成功但收款失敗時，同一張單只重試收款，避免重複建單。
    int? id = _unpaid != null &&
            _unpaid!.plate == o.plateNumber &&
            _unpaid!.serviceId == o.serviceId
        ? _unpaid!.orderId
        : null;
    try {
      id ??= await _api.createOrder(o, op);
      await _api.pay(id, o.method, o.amount, op);
      _unpaid = null;
      await refresh();
      return null;
    } on ApiException catch (e) {
      if (id != null) {
        _unpaid = (orderId: id, plate: o.plateNumber, serviceId: o.serviceId);
        await refresh();
        return '訂單 #$id 已建立，但收款失敗：${e.message}（再按一次會重試收款）';
      }
      return e.message;
    }
  }

  ({int orderId, String plate, int serviceId})? _unpaid;

  void _notify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _timer?.cancel();
    super.dispose();
  }
}
