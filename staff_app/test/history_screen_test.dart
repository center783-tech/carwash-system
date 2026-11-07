import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/api/staff_api.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/reservation.dart';
import 'package:staff_app/screens/history_screen.dart';

class _HistoryApi implements StaffApi {
  final List<DateTime> requested = [];

  @override
  Future<List<Order>> ordersOn(DateTime date) async {
    requested.add(date);
    return [
      Order(
          id: 1,
          time: '10:00',
          plateNumber: 'OLD-0001',
          walkIn: true,
          serviceName: '基本洗車',
          status: OrderStatus.checkedIn,
          amount: 300,
          paid: true),
    ];
  }

  @override
  Future<List<OnlineReservation>> reservationsOn(DateTime date) async =>
      const [];

  @override
  dynamic noSuchMethod(Invocation invocation) => throw UnimplementedError();
}

void main() {
  testWidgets('預設查昨天，唯讀顯示並可切換日期', (tester) async {
    tester.view.physicalSize = const Size(1600, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final api = _HistoryApi();
    await tester.pumpWidget(MaterialApp(home: HistoryScreen(api: api)));
    await tester.pumpAndSettle();

    final yesterday =
        DateUtils.addDaysToDate(DateUtils.dateOnly(DateTime.now()), -1);
    expect(api.requested.single, yesterday);
    expect(find.text('OLD-0001'), findsOneWidget);
    // 唯讀：沒有修改、刪除與狀態按鈕
    expect(find.byKey(const Key('edit-1')), findsNothing);
    expect(find.byType(FilledButton), findsNothing);

    await tester.tap(find.byKey(const Key('history-prev-day')));
    await tester.pumpAndSettle();
    expect(api.requested.last, DateUtils.addDaysToDate(yesterday, -1));

    // 車牌搜尋找不到時顯示提示
    await tester.enterText(find.byKey(const Key('plate-search')), 'ZZZ');
    await tester.pumpAndSettle();
    expect(find.text('找不到符合的車牌'), findsOneWidget);
  });
}
