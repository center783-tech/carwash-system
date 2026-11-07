import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/api/api_exception.dart';
import 'package:staff_app/api/staff_api.dart';
import 'package:staff_app/models/daily_summary.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/plate.dart';
import 'package:staff_app/models/reservation.dart';
import 'package:staff_app/models/service_item.dart';
import 'package:staff_app/providers/console_provider.dart';
import 'package:staff_app/providers/session_store.dart';

/// 只實作操作台載入會用到的端點，其餘丟 UnimplementedError。
class FakeStaffApi implements StaffApi {
  List<Order> orders = const [];
  List<OnlineReservation> reservations = const [];
  ApiException? ordersError;
  String correctPin = '1234';

  @override
  Future<List<Employee>> listEmployees() async => const [];
  @override
  Future<List<ServiceItem>> listServices() async => const [];
  @override
  Future<List<Order>> todayOrders() async {
    if (ordersError != null) throw ordersError!;
    return orders;
  }

  @override
  Future<List<OnlineReservation>> todayReservations() async => reservations;
  @override
  Future<void> verifyPin(int employeeId, String pin) async {
    if (pin != correctPin) throw const ApiException('PIN 碼錯誤', 400);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => throw UnimplementedError();
}

Order order(int id, String time, OrderStatus status,
        {String plate = 'ABC-1234', num amount = 0, bool paid = false}) =>
    Order(
        id: id,
        time: time,
        plateNumber: plate,
        walkIn: true,
        serviceName: '基本洗車',
        status: status,
        amount: amount,
        paid: paid);

OnlineReservation reservation(int id, String start, OrderStatus status,
        {String plate = 'RES-0001',
        num amount = 0,
        bool paid = false,
        String? method}) =>
    OnlineReservation(
        id: id,
        start: start,
        end: start,
        plateNumber: plate,
        memberName: '',
        serviceName: '基本洗車',
        status: status,
        totalAmount: amount,
        paid: paid,
        paymentMethod: method);

void main() {
  late FakeStaffApi api;
  late List<int> alerts;
  late ConsoleProvider c;

  setUp(() {
    api = FakeStaffApi();
    alerts = [];
    c = ConsoleProvider(api, MemorySessionStore(),
        autoRefresh: false, onNewReservations: alerts.add);
  });

  tearDown(() => c.dispose());

  group('新線上預約提醒', () {
    test('第一次載入不提醒，之後多出來的才提醒並累計紅點', () async {
      api.reservations = [reservation(1, '09:00', OrderStatus.pending)];
      await c.refresh();
      expect(alerts, isEmpty);
      expect(c.unseenReservations, 0);

      api.reservations = [
        reservation(1, '09:00', OrderStatus.pending),
        reservation(2, '10:00', OrderStatus.pending),
        reservation(3, '11:00', OrderStatus.pending),
      ];
      await c.refresh();
      expect(alerts, [2]);
      expect(c.unseenReservations, 2);

      c.setReservationTabActive(true);
      expect(c.unseenReservations, 0);
    });

    test('正在看線上預約時只播提示音，不加紅點', () async {
      await c.refresh();
      c.setReservationTabActive(true);
      api.reservations = [reservation(5, '09:00', OrderStatus.pending)];
      await c.refresh();
      expect(alerts, [1]);
      expect(c.unseenReservations, 0);
    });
  });

  group('列表排序與篩選', () {
    setUp(() {
      api.orders = [
        order(1, '09:00', OrderStatus.completed, plate: 'AAA-1111'),
        order(2, '10:00', OrderStatus.checkedIn, plate: 'BBB-2222'),
        order(3, '11:00', OrderStatus.inProgress, plate: 'CCC-3333'),
      ];
      api.reservations = [
        reservation(10, '09:30', OrderStatus.confirmed, plate: 'DDD-4444'),
        reservation(11, '08:00', OrderStatus.completed, plate: 'EEE-5555'),
      ];
    });

    test('已完成的排到最後', () async {
      await c.refresh();
      expect(c.visibleOrders.map((o) => o.id), [2, 3, 1]);
    });

    test('隱藏已完成', () async {
      await c.refresh();
      c.setHideFinished(true);
      expect(c.visibleOrders.map((o) => o.id), [2, 3]);
      expect(c.visibleReservations.map((r) => r.id), [10]);
    });

    test('車牌搜尋不分大小寫、忽略連字號', () async {
      await c.refresh();
      c.setPlateQuery('bbb2');
      expect(c.visibleOrders.map((o) => o.id), [2]);
      expect(c.visibleReservations, isEmpty);
    });

    test('全部：依時間合併，已結束的排最後', () async {
      await c.refresh();
      String key(Object x) => x is Order ? 'o${x.id}' : 'r${(x as OnlineReservation).id}';
      expect(c.timeline.map(key), ['r10', 'o2', 'o3', 'r11', 'o1']);
    });
  });

  test('連線失敗時標示錯誤，不更新最後更新時間', () async {
    await c.refresh();
    final ok = c.lastUpdated;
    expect(ok, isNotNull);
    expect(c.hasError, isFalse);

    api.ordersError = const ApiException('無法連線到伺服器，請檢查網路', null);
    await c.refresh();
    expect(c.hasError, isTrue);
    expect(c.lastUpdated, ok);
  });

  test('PIN 碼驗證回傳錯誤訊息', () async {
    expect(await c.verifyPin(1, '1234'), isNull);
    expect(await c.verifyPin(1, '0000'), 'PIN 碼錯誤');
  });

  test('收款統計：只算已收款，現金與線上付款分開', () {
    final s = DailySummary.of([
      order(1, '09:00', OrderStatus.completed, amount: 300, paid: true),
      order(2, '10:00', OrderStatus.checkedIn, amount: 500, paid: true),
      order(3, '11:00', OrderStatus.checkedIn, amount: 700),
    ], [
      reservation(10, '09:00', OrderStatus.completed,
          amount: 800, paid: true, method: 'CASH'),
      reservation(11, '10:00', OrderStatus.confirmed,
          amount: 1200, paid: true, method: 'NEWEBPAY'),
      reservation(12, '11:00', OrderStatus.confirmed, amount: 999),
    ]);
    expect(s.walkInCash, 800);
    expect(s.walkInCount, 2);
    expect(s.reservationCash, 800);
    expect(s.onlinePaid, 1200);
    expect(s.cashTotal, 1600);
  });

  test('車牌比對', () {
    expect(plateMatches('ABC-1234', 'abc1234'), isTrue);
    expect(plateMatches('ABC-1234', ' c-12 '), isTrue);
    expect(plateMatches('ABC-1234', ''), isTrue);
    expect(plateMatches('ABC-1234', 'XYZ'), isFalse);
  });
}
