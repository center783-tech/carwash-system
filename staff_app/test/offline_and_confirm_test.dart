import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/api/api_exception.dart';
import 'package:staff_app/api/staff_api.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/reservation.dart';
import 'package:staff_app/models/service_item.dart';
import 'package:staff_app/providers/console_provider.dart';
import 'package:staff_app/providers/pending_orders.dart';
import 'package:staff_app/providers/session_store.dart';

/// 模擬後端：可切換斷網、車位已滿；同一個 clientRequestId 只建一次。
class FakeApi implements StaffApi {
  bool offline = false;
  bool zoneFull = false;
  final Map<String, int> created = {};
  final List<NewOrder> requests = [];
  final Set<int> paid = {};
  int _nextId = 1;

  void _net() {
    if (offline) throw const ApiException('無法連線到伺服器，請檢查網路', null, true);
  }

  @override
  Future<List<Employee>> listEmployees() async => const [Employee(id: 9, name: '操作人')];
  @override
  Future<List<ServiceItem>> listServices() async => const [];
  @override
  Future<List<Order>> todayOrders() async {
    _net();
    return const [];
  }

  @override
  Future<List<OnlineReservation>> todayReservations() async {
    _net();
    return const [];
  }

  @override
  Future<int> createOrder(NewOrder o, int operatorId) async {
    _net();
    requests.add(o);
    final existing = created[o.clientRequestId];
    if (existing != null) return existing;
    if (zoneFull && !o.force) {
      throw const ApiException('所有停車區都已滿。仍要建立嗎？', 409);
    }
    return created[o.clientRequestId!] = _nextId++;
  }

  @override
  Future<void> pay(int orderId, PayMethod method, num amount, int operatorId) async {
    _net();
    if (!paid.add(orderId)) throw const ApiException('訂單已收款', 400);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => throw UnimplementedError();
}

const _order = NewOrder(
    plateNumber: 'ABC-1234', serviceIds: [1], method: PayMethod.cash, amount: 300);

void main() {
  late FakeApi api;
  late MemorySessionStore store;
  late ConsoleProvider c;

  setUp(() async {
    api = FakeApi();
    store = MemorySessionStore();
    c = ConsoleProvider(api, store, autoRefresh: false);
    await c.init();
    await c.setOperator(9);
  });

  test('斷網時先暫存在平板，連線恢復後自動補送且只建一次', () async {
    api.offline = true;
    expect(await c.createAndPay(_order), isNull);
    expect(c.lastSubmitQueued, isTrue);
    expect(c.pendingOrders, hasLength(1));
    expect(c.pendingOrders.first.order.orderedAt, isNotNull);
    expect(await store.read(PendingOrderQueue.storeKey), isNotNull);

    // App 重開也讀得到暫存單
    final reopened = ConsoleProvider(api, store, autoRefresh: false);
    api.offline = false;
    await reopened.init();
    expect(reopened.pendingOrders, isEmpty);
    expect(api.created, hasLength(1));
    expect(api.paid, hasLength(1));
    expect(await store.read(PendingOrderQueue.storeKey), isNull);

    // 再補送一次也不會重複建單
    await reopened.flushPending();
    expect(api.created, hasLength(1));
  });

  test('車位已滿時詢問，取消就不建立，確認後帶 force 建立', () async {
    api.zoneFull = true;
    final asked = <String>[];

    expect(await c.createAndPay(_order, confirm: (m) async {
      asked.add(m);
      return false;
    }), '已取消，訂單未建立');
    expect(api.created, isEmpty);

    expect(await c.createAndPay(_order, confirm: (m) async {
      asked.add(m);
      return true;
    }), isNull);
    expect(asked, hasLength(2));
    expect(asked.first, contains('已滿'));
    expect(api.created, hasLength(1));
    expect(api.requests.last.force, isTrue);
  });

  test('同一張單重按只用同一個單號（收款失敗重試不會重複建單）', () async {
    api.zoneFull = true;
    await c.createAndPay(_order, confirm: (_) async => false);
    await c.createAndPay(_order, confirm: (_) async => false);
    final ids = api.requests.map((r) => r.clientRequestId).toSet();
    expect(ids, hasLength(1));
  });

  test('NewOrder 可以存成 JSON 再讀回來', () {
    final o = _order.copyWith(
        clientRequestId: newClientRequestId(), orderedAt: DateTime(2026, 11, 10, 9, 30), force: true);
    final back = NewOrder.fromJson(o.toJson());
    expect(back.plateNumber, 'ABC-1234');
    expect(back.clientRequestId, o.clientRequestId);
    expect(back.orderedAt, DateTime(2026, 11, 10, 9, 30));
    expect(back.force, isTrue);
  });
}
