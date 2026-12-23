import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart' show DateUtils;

import '../api/api_exception.dart';
import '../api/staff_api.dart';
import '../api/staff_events.dart';
import '../config.dart';
import '../models/availability.dart';
import '../models/customer.dart';
import '../models/daily_summary.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/plate.dart';
import '../models/reservation.dart';
import '../models/reservation_cancel.dart';
import '../models/service_item.dart';
import 'pending_orders.dart';
import 'session_store.dart';

/// 需要現場確認時跳出的對話框；回傳 true 代表「仍要建立／指派」。
typedef ConfirmPrompt = Future<bool> Function(String message);

class ConsoleProvider extends ChangeNotifier {
  ConsoleProvider(this._api, this._store,
      {bool autoRefresh = true, this.onNewReservations, StaffEvents? events})
      : _events = events,
        _pending = PendingOrderQueue(_store) {
    if (autoRefresh) {
      _timer = Timer.periodic(AppConfig.refreshInterval, (_) => _pollTick());
    }
  }

  /// 即時推播連著時，輪詢放慢到這個間隔當作備援。
  static const _pollWhenLive = Duration(seconds: 90);

  static const operatorKey = 'operator_id';

  final StaffApi _api;
  final SessionStore _store;
  final StaffEvents? _events;
  final PendingOrderQueue _pending;
  Timer? _timer;
  Timer? _eventDebounce;
  bool _flushing = false;
  bool _disposed = false;
  final _closed = Completer<void>();

  /// 登出（操作台關閉）時完成；還開著的操作人、確認視窗據此自動關閉。
  Future<void> get closed => _closed.future;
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

  /// 正在取消的預約；一次只處理一筆。
  int? cancellingReservationId;

  /// 已確認取消的預約：較早送出的查詢晚回來時，不會讓它重新出現。
  final Set<int> _cancelledReservationIds = {};

  /// 有新的線上預約進來時呼叫（播提示音），參數是新增幾筆。
  final void Function(int count)? onNewReservations;

  /// 最後一次兩邊都載入成功的時間；有錯誤時畫面顯示連線異常。
  DateTime? lastUpdated;
  bool get hasError => queueError != null || reservationError != null;

  /// 即時推播是否連著（畫面顯示「即時」）；沒連上時靠輪詢更新。
  bool get liveConnected => _events?.connected ?? false;

  /// 斷網時暫存在平板、還沒上傳的現場訂單。
  List<PendingOrder> get pendingOrders => _pending.items;

  /// 最近一次建單是否因為斷網而先暫存（表單據此顯示不同的提示）。
  bool lastSubmitQueued = false;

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
    await _pending.load();
    await _loadCatalog();
    await refresh();
    initialLoading = false;
    _notify();
    final events = _events;
    if (events != null && !_disposed) {
      events.onStatus = (_) => _notify();
      events.onChange = _onServerChange;
      events.start();
    }
  }

  /// 推播通知資料有變：短時間內多筆合併成一次重新載入。
  void _onServerChange() {
    _eventDebounce?.cancel();
    _eventDebounce = Timer(const Duration(milliseconds: 300), () => refresh());
  }

  /// 輪詢：推播連著而且最近剛更新過就跳過，只在推播斷掉時密集輪詢。
  void _pollTick() {
    final last = lastUpdated;
    if (liveConnected &&
        last != null &&
        DateTime.now().difference(last) < _pollWhenLive) {
      return;
    }
    refresh();
  }

  /// 員工與服務項目；開 App 時網路不通會是空的，之後重新整理時再補載。
  Future<void> _loadCatalog() async {
    // 各自載入，一邊失敗不影響另一邊
    try {
      employees = await _api.listEmployees();
      if (operatorId != null && !employees.any((e) => e.id == operatorId)) {
        operatorId = null;
      }
    } on ApiException catch (e) {
      queueError = e.message;
    }
    try {
      services = await _api.listServices();
    } on ApiException catch (e) {
      queueError = e.message;
    }
  }

  /// 員工名單是空的時候（開 App 時沒網路）重新載入。
  Future<void> reloadEmployees() async {
    await _loadCatalog();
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
      if (employees.isEmpty || services.isEmpty) await _loadCatalog();
      // 現場訂單與線上預約各自載入，一邊失敗不影響另一邊。
      try {
        orders = await _api.todayOrders();
        queueError = null;
      } on ApiException catch (e) {
        queueError = e.message;
      }
      try {
        final loaded = await _api.todayReservations();
        reservations = loaded
            .where((r) => !_cancelledReservationIds.contains(r.id))
            .toList();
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
    // 連線恢復就把離線暫存的訂單補送上去
    if (!hasError && !_pending.isEmpty) await flushPending();
  }

  /// 補送離線暫存的訂單。網路還沒好就停下來等下一次；其他錯誤記在該筆上給現場人員處理。
  Future<void> flushPending() async {
    if (_flushing || _pending.isEmpty) return;
    _flushing = true;
    var sent = false;
    try {
      for (final p in _pending.items) {
        if (p.error != null) continue;
        try {
          await _submit(p.order, p.operatorId);
          await _pending.remove(p.id);
          sent = true;
        } on ApiException catch (e) {
          if (e.network) break;
          await _pending.replace(p.withError(e.message));
        }
        _notify();
      }
    } finally {
      _flushing = false;
      _notify();
    }
    if (sent) await refresh();
  }

  /// 補送失敗的暫存單：重試（清掉錯誤）或放棄。
  Future<void> retryPending(PendingOrder p) async {
    await _pending.replace(p.withError(null));
    _notify();
    await flushPending();
  }

  Future<void> discardPending(PendingOrder p) async {
    await _pending.remove(p.id);
    _notify();
  }

  /// 開單前查詢停車區與員工；查不到（離線等）回傳 null，表單照常可以送出。
  Future<StaffAvailability?> availability(List<int> serviceIds) async {
    try {
      return await _api.availability(serviceIds);
    } catch (_) {
      return null;
    }
  }

  /// 用車牌／電話查客人；查不到或離線回傳 null。
  Future<CustomerInfo?> lookupCustomer(String? plate, String? phone) async {
    try {
      final info = await _api.lookupCustomer(plate: plate, phone: phone);
      return info.found ? info : null;
    } catch (_) {
      return null;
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

  /// 店家取消預約，從按下按鈕到處理完都鎖住，期間再按不會有作用。
  ///
  /// - [ensureOperator]：還沒選操作人時請現場人員選（含 PIN）；回傳 null 代表可以繼續。
  /// - [confirm]：用剛查到的最新資料讓店員確認。
  /// - 一定要連線：不進離線暫存，也不自動重送；沒收到結果時只重新查詢狀態。
  ///
  /// 回傳 null 代表店員按了返回，或已有取消正在處理。
  Future<CancelOutcome?> cancelReservation(
    OnlineReservation r, {
    required Future<String?> Function() ensureOperator,
    required Future<bool> Function(OnlineReservation current) confirm,
  }) async {
    if (cancellingReservationId != null || !busyReservationIds.add(r.id)) {
      return null;
    }
    cancellingReservationId = r.id;
    _notify();
    // 登出（可能已換帳號）後就中止，不能用新的登入身分送出舊的取消
    const loggedOut = CancelOutcome.message('已登出，取消沒有送出');
    try {
      if (operatorId == null) {
        final err = await ensureOperator();
        if (_disposed) return loggedOut;
        if (err != null) return CancelOutcome.message(err);
      }
      final OnlineReservation current;
      try {
        // 列表可能是舊的（客人也許剛付款），確認視窗要顯示最新狀態
        current = await _api.getReservation(r.id);
      } on ApiException catch (e) {
        return CancelOutcome.message(
            e.statusCode == 401 ? sessionExpired : e.message);
      } catch (_) {
        return const CancelOutcome.message('讀不到這筆預約的最新資料，取消沒有送出，請重新整理後再試');
      }
      if (_disposed) return loggedOut;
      _replaceReservation(current);
      if (!current.canCancel) {
        return const CancelOutcome.message('這筆預約的狀態已改變，無法取消');
      }
      final confirmed = await confirm(current);
      if (_disposed) return loggedOut;
      if (!confirmed) return null;
      final op = operatorId;
      if (op == null) return const CancelOutcome.message('請先選擇操作人');
      final OnlineReservation after;
      try {
        after = await _api.cancelReservation(r.id, op);
      } on ApiException catch (e) {
        return await _cancelFailed(e, current);
      } catch (_) {
        // 已送出但看不懂回應：當作沒收到結果，重新查詢狀態
        return await _cancelFailed(const ApiException('', null, true), current);
      }
      _removeCancelled(r.id);
      return successOutcome(current, after);
    } finally {
      cancellingReservationId = null;
      busyReservationIds.remove(r.id);
      _notify();
    }
  }

  Future<CancelOutcome> _cancelFailed(
      ApiException error, OnlineReservation before) async {
    // 清掉操作人並重載名單，下次按取消會先請店員選人；不可改成不帶操作人重送
    if (!_disposed && operatorRejected(error)) {
      await setOperator(null);
      await reloadEmployees();
    }
    OnlineReservation? fresh;
    // 登入已失效就不重查（查不到，也不能用新的登入身分查）
    if (!_disposed && error.statusCode != 401) {
      try {
        fresh = await _api.getReservation(before.id);
      } catch (_) {
        fresh = null; // 任何原因讀不到，都請店員重新整理確認
      }
    }
    if (fresh?.status == OrderStatus.cancelled) {
      // 例如回應逾時，但後端其實已經處理完
      _removeCancelled(before.id);
      return successOutcome(before, fresh!, message: '這筆預約已取消');
    }
    if (fresh != null) _replaceReservation(fresh);
    return CancelOutcome.dialog(
        failureTitle(error), failureLines(error, before, fresh));
  }

  void _replaceReservation(OnlineReservation fresh) {
    if (fresh.status == OrderStatus.cancelled) {
      _removeCancelled(fresh.id);
      return;
    }
    reservations = [for (final r in reservations) r.id == fresh.id ? fresh : r];
    _notify();
  }

  /// 先從畫面拿掉，再在背景重新載入，不讓店員等。
  void _removeCancelled(int id) {
    if (_disposed) return;
    _cancelledReservationIds.add(id);
    reservations = reservations.where((r) => r.id != id).toList();
    _notify();
    unawaited(refresh());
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
  /// 指派的員工正在忙時會先用 [confirm] 詢問，確認後再強制指派。
  Future<String?> updateOrder(Order order,
      {required String plateNumber,
      required List<int> serviceIds,
      int? employeeId,
      ConfirmPrompt? confirm}) async {
    Future<String?> run(bool force) => _mutate(order, (op) => _api.updateOrder(order.id,
        plateNumber: plateNumber,
        serviceIds: serviceIds,
        employeeId: employeeId,
        operatorId: op,
        force: force));
    final err = await run(false);
    if (err != null && _lastMutateNeedsConfirm && confirm != null) {
      if (!await confirm(err)) return '已取消修改';
      return run(true);
    }
    return err;
  }

  bool _lastMutateNeedsConfirm = false;

  /// 刪除訂單；成功回傳 null，失敗回傳錯誤訊息。
  Future<String?> deleteOrder(Order order) =>
      _mutate(order, (op) => _api.deleteOrder(order.id, op));

  Future<String?> _mutate(Order order, Future<void> Function(int op) run) async {
    _lastMutateNeedsConfirm = false;
    final op = operatorId;
    if (op == null) return '請先選擇操作人';
    if (!busyOrderIds.add(order.id)) return null;
    _notify();
    try {
      await run(op);
      await refresh();
      return null;
    } on ApiException catch (e) {
      _lastMutateNeedsConfirm = e.needsConfirm;
      return e.message;
    } finally {
      busyOrderIds.remove(order.id);
      _notify();
    }
  }

  /// 建單後收款；成功（含斷網先暫存）回傳 null，失敗回傳錯誤訊息。
  ///
  /// - 車位已滿或員工正在忙：用 [confirm] 詢問，確認後強制建立。
  /// - 連不到伺服器：客人已付現金，訂單先存在平板，連線恢復後自動補送（[lastSubmitQueued] 為 true）。
  /// - 每張單有自己的 clientRequestId，逾時重試或補送都不會重複建單；
  ///   上次建單成功但收款失敗時，再按一次同一張單只會重試收款。
  Future<String?> createAndPay(NewOrder o, {ConfirmPrompt? confirm}) async {
    lastSubmitQueued = false;
    final op = operatorId;
    if (op == null) return '請先選擇操作人';

    final key = _attemptKey(o);
    final requestId =
        _lastAttempt?.key == key ? _lastAttempt!.requestId : newClientRequestId();
    _lastAttempt = (key: key, requestId: requestId);
    var order = o.copyWith(clientRequestId: requestId);
    final attemptedAt = DateTime.now();

    while (true) {
      try {
        await _submit(order, op);
        _lastAttempt = null;
        await refresh();
        return null;
      } on ApiException catch (e) {
        if (e.needsConfirm && !order.force && confirm != null) {
          if (!await confirm(e.message)) return '已取消，訂單未建立';
          order = order.copyWith(force: true);
          continue;
        }
        if (!e.network) {
          // 可能已建單但收款失敗：重新載入讓佇列看得到；再按一次會用同一張單重試收款
          unawaited(refresh());
          return e.message;
        }
        // 現場已收現金，不能因為網路問題擋住客人：先存平板，之後補送（補送時不再檢查車位）
        await _pending.add(PendingOrder(
          order: order.copyWith(orderedAt: attemptedAt, force: true),
          operatorId: op,
        ));
        _lastAttempt = null;
        lastSubmitQueued = true;
        _notify();
        return null;
      }
    }
  }

  /// 建立（同單號只會建一次）後收款；已經收過款就當作成功。
  Future<void> _submit(NewOrder o, int op) async {
    final id = await _api.createOrder(o, op);
    try {
      await _api.pay(id, o.method, o.amount, op);
    } on ApiException catch (e) {
      if (e.message.contains('已收款')) return;
      rethrow;
    }
  }

  String _attemptKey(NewOrder o) =>
      '${o.plateNumber}|${o.serviceIds.join(',')}|${o.amount}|${o.employeeId}';

  ({String key, String requestId})? _lastAttempt;

  void _notify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _closed.complete();
    _timer?.cancel();
    _eventDebounce?.cancel();
    _events?.stop();
    super.dispose();
  }
}
