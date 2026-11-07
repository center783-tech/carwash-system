import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart' show DateUtils;

import '../api/api_exception.dart';
import '../api/staff_api.dart';
import '../config.dart';
import '../models/daily_summary.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/plate.dart';
import '../models/reservation.dart';
import '../models/service_item.dart';
import 'session_store.dart';

class ConsoleProvider extends ChangeNotifier {
  ConsoleProvider(this._api, this._store,
      {bool autoRefresh = true, this.onNewReservations}) {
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

  /// 有新的線上預約進來時呼叫（播提示音），參數是新增幾筆。
  final void Function(int count)? onNewReservations;

  /// 最後一次兩邊都載入成功的時間；有錯誤時畫面顯示連線異常。
  DateTime? lastUpdated;
  bool get hasError => queueError != null || reservationError != null;

  bool hideFinished = false;
  String plateQuery = '';

  /// 還沒看過的新線上預約筆數（分頁上的紅點）。
  int unseenReservations = 0;
  bool _reservationTabActive = false;
  Set<int>? _knownReservationIds;
  DateTime? _knownDay;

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
        _detectNewReservations();
      } on ApiException catch (e) {
        reservationError = e.message;
      }
      if (!hasError) lastUpdated = DateTime.now();
    } finally {
      _refreshing = false;
      _notify();
    }
  }

  /// 第一次載入與跨日時只記錄現有預約，之後多出來的才算新預約。
  void _detectNewReservations() {
    final ids = {for (final r in reservations) r.id};
    final today = DateUtils.dateOnly(DateTime.now());
    final known = _knownReservationIds;
    if (known != null && _knownDay == today) {
      final added = ids.difference(known).length;
      if (added > 0) {
        if (!_reservationTabActive) unseenReservations += added;
        onNewReservations?.call(added);
      }
    }
    _knownReservationIds = ids;
    _knownDay = today;
  }

  /// 目前看的分頁有沒有包含線上預約；看到了就清掉紅點。
  void setReservationTabActive(bool active) {
    _reservationTabActive = active;
    if (active && unseenReservations > 0) {
      unseenReservations = 0;
      _notify();
    }
  }

  void setHideFinished(bool value) {
    hideFinished = value;
    _notify();
  }

  void setPlateQuery(String value) {
    plateQuery = value;
    _notify();
  }

  /// 依車牌搜尋過濾；已結束的排到最後，勾選「隱藏已完成」時不顯示。
  List<Order> get visibleOrders =>
      _visible(orders, (o) => o.finished, (o) => o.plateNumber);

  List<OnlineReservation> get visibleReservations =>
      _visible(reservations, (r) => r.finished, (r) => r.plateNumber);

  /// 「全部」分頁：現場訂單與線上預約依時間排在一起，已結束的排最後。
  List<Object> get timeline {
    String time(Object x) => x is Order ? x.time : (x as OnlineReservation).start;
    int done(Object x) =>
        (x is Order ? x.finished : (x as OnlineReservation).finished) ? 1 : 0;
    return <Object>[...visibleOrders, ...visibleReservations]..sort((a, b) {
        final d = done(a) - done(b);
        return d != 0 ? d : time(a).compareTo(time(b));
      });
  }

  DailySummary get summary => DailySummary.of(orders, reservations);

  List<T> _visible<T>(
      List<T> list, bool Function(T) finished, String Function(T) plate) {
    final active = <T>[], done = <T>[];
    for (final x in list) {
      if (!plateMatches(plate(x), plateQuery)) continue;
      (finished(x) ? done : active).add(x);
    }
    return hideFinished ? active : [...active, ...done];
  }

  /// 驗證操作人 PIN 碼；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> verifyPin(int employeeId, String pin) async {
    try {
      await _api.verifyPin(employeeId, pin);
      return null;
    } on ApiException catch (e) {
      return e.message;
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
