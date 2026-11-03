import 'dart:async';

import 'package:flutter/foundation.dart';

import '../api/api_exception.dart';
import '../api/staff_api.dart';
import '../config.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/reservation.dart';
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
  List<OnlineReservation> reservations = const [];
  String? queueError;
  String? reservationError;
  final Set<int> busyReservationIds = {};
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
      // 現場訂單與線上預約各自載入，一邊失敗不影響另一邊。
      try {
        orders = await _api.todayOrders();
        queueError = null;
      } on ApiException catch (e) {
        queueError = e.message;
      }
      try {
        reservations = await _api.todayReservations();
        reservationError = null;
      } on ApiException catch (e) {
        reservationError = e.message;
      }
    } finally {
      _refreshing = false;
      _notify();
    }
  }

  /// 線上預約的下一步（確認／收現金／完成）；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> runReservationAction(OnlineReservation r,
      {ReservationAction? action}) async {
    final act = action ?? r.nextAction;
    if (act == null || !busyReservationIds.add(r.id)) return null;
    _notify();
    try {
      switch (act) {
        case ReservationAction.confirm:
          await _api.confirmReservation(r.id);
        case ReservationAction.collectCash:
          await _api.collectReservationCash(r.id);
        case ReservationAction.complete:
          await _api.completeReservation(r.id);
      }
      await refresh();
      return null;
    } on ApiException catch (e) {
      return e.message;
    } finally {
      busyReservationIds.remove(r.id);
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

  /// 修改訂單；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> updateOrder(Order order,
      {required String plateNumber,
      required List<int> serviceIds,
      int? employeeId}) =>
      _mutate(order, (op) => _api.updateOrder(order.id,
          plateNumber: plateNumber,
          serviceIds: serviceIds,
          employeeId: employeeId,
          operatorId: op));

  /// 刪除訂單；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> deleteOrder(Order order) =>
      _mutate(order, (op) => _api.deleteOrder(order.id, op));

  Future<String?> _mutate(Order order, Future<void> Function(int op) run) async {
    final op = operatorId;
    if (op == null) return '請先選擇操作人';
    if (!busyOrderIds.add(order.id)) return null;
    _notify();
    try {
      await run(op);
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
            listEquals(_unpaid!.serviceIds, o.serviceIds)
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
        _unpaid = (orderId: id, plate: o.plateNumber, serviceIds: o.serviceIds);
        await refresh();
        return '訂單 #$id 已建立，但收款失敗：${e.message}（再按一次會重試收款）';
      }
      return e.message;
    }
  }

  ({int orderId, String plate, List<int> serviceIds})? _unpaid;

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
