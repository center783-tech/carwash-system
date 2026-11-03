import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/reservation.dart';
import 'package:staff_app/widgets/reservation_tile.dart';

OnlineReservation _r(OrderStatus status, {bool paid = false, String? method}) =>
    OnlineReservation(
      id: 5,
      start: '10:00',
      end: '11:00',
      plateNumber: 'ABC-123',
      memberName: '王小明',
      serviceName: '基本洗車',
      status: status,
      totalAmount: 300,
      paid: paid,
      paymentMethod: method,
    );

void main() {
  group('nextAction', () {
    test('待確認 → 確認預約', () {
      expect(_r(OrderStatus.pending).nextAction, ReservationAction.confirm);
    });
    test('已確認未付款 → 收現金', () {
      expect(_r(OrderStatus.confirmed).nextAction, ReservationAction.collectCash);
    });
    test('已確認已付款 → 完成', () {
      expect(_r(OrderStatus.confirmed, paid: true, method: 'NEWEBPAY').nextAction,
          ReservationAction.complete);
    });
    test('已完成沒有下一步', () {
      expect(_r(OrderStatus.completed, paid: true).nextAction, isNull);
    });
  });

  test('fromJson 解析 ReservationResponse', () {
    final r = OnlineReservation.fromJson({
      'id': 9,
      'plateNumber': 'XYZ-9',
      'memberName': '陳大華',
      'serviceName': '鍍膜',
      'employeeName': null,
      'timeSlotStart': '13:30:00',
      'timeSlotEnd': '14:30:00',
      'status': 'CONFIRMED',
      'totalAmount': 2500.0,
      'paymentStatus': 'PAID',
      'paymentMethod': 'CASH',
    });
    expect(r.start, '13:30');
    expect(r.status, OrderStatus.confirmed);
    expect(r.paid, isTrue);
    expect(r.paymentLabel, '已收現金');
  });

  testWidgets('按鈕顯示對應動作並可點擊', (tester) async {
    var taps = 0;
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: ReservationTile(
            reservation: _r(OrderStatus.confirmed),
            busy: false,
            onAction: () => taps++,
            onCollectCash: () {}),
      ),
    ));
    expect(find.text('現場收款'), findsOneWidget);
    expect(find.text('未付款'), findsOneWidget);
    await tester.tap(find.byKey(const Key('reservation-action-5')));
    expect(taps, 1);
  });

  testWidgets('待確認且未付款的預約也能直接現場收款', (tester) async {
    var collected = 0, actions = 0;
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: ReservationTile(
            reservation: _r(OrderStatus.pending),
            busy: false,
            onAction: () => actions++,
            onCollectCash: () => collected++),
      ),
    ));
    expect(find.text('確認預約'), findsOneWidget);
    await tester.tap(find.byKey(const Key('reservation-collect-5')));
    expect(collected, 1);
    expect(actions, 0);
  });

  testWidgets('已付款或已完成的預約沒有現場收款按鈕', (tester) async {
    for (final r in [
      _r(OrderStatus.confirmed, paid: true, method: 'CASH'),
      _r(OrderStatus.completed, paid: true),
    ]) {
      await tester.pumpWidget(MaterialApp(
        home: Scaffold(
          body: ReservationTile(
              reservation: r, busy: false, onAction: () {}, onCollectCash: () {}),
        ),
      ));
      expect(find.byKey(const Key('reservation-collect-5')), findsNothing);
    }
  });
}
