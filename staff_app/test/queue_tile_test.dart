import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/widgets/queue_tile.dart';

Widget _host(Order o, {VoidCallback? onEdit, VoidCallback? onDelete}) =>
    MaterialApp(
      home: Scaffold(
        body: QueueTile(
          order: o,
          busy: false,
          onAction: () {},
          onEdit: onEdit ?? () {},
          onDelete: onDelete ?? () {},
        ),
      ),
    );

Order _order(OrderStatus s) => Order(
    id: 7,
    time: '10:00',
    plateNumber: 'ABC-123',
    walkIn: true,
    serviceName: '基本洗車',
    status: s);

void main() {
  testWidgets('未完成訂單可修改與刪除', (tester) async {
    var edited = 0, deleted = 0;
    await tester.pumpWidget(_host(_order(OrderStatus.checkedIn),
        onEdit: () => edited++, onDelete: () => deleted++));
    await tester.tap(find.byKey(const Key('edit-7')));
    await tester.tap(find.byKey(const Key('delete-7')));
    expect(edited, 1);
    expect(deleted, 1);
  });

  testWidgets('唯讀（歷史訂單）只顯示狀態，沒有任何按鈕', (tester) async {
    await tester.pumpWidget(MaterialApp(
        home: Scaffold(body: QueueTile(order: _order(OrderStatus.checkedIn)))));
    expect(find.byKey(const Key('edit-7')), findsNothing);
    expect(find.byKey(const Key('delete-7')), findsNothing);
    expect(find.byType(FilledButton), findsNothing);
    expect(find.text(OrderStatus.checkedIn.label), findsOneWidget);
  });

  testWidgets('已完成訂單不能修改或刪除', (tester) async {
    await tester.pumpWidget(_host(_order(OrderStatus.completed)));
    expect(find.byKey(const Key('edit-7')), findsNothing);
    expect(find.byKey(const Key('delete-7')), findsNothing);
  });
}
