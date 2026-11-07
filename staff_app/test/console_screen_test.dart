import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:staff_app/api/api_client.dart';
import 'package:staff_app/api/staff_api.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/service_item.dart';
import 'package:staff_app/providers/auth_provider.dart';
import 'package:staff_app/providers/console_provider.dart';
import 'package:staff_app/providers/session_store.dart';
import 'package:staff_app/screens/console_screen.dart';

import 'console_provider_test.dart' show FakeStaffApi, order, reservation;

class _Api extends FakeStaffApi {
  @override
  Future<List<Employee>> listEmployees() async => const [
        Employee(id: 1, name: '小王'),
        Employee(id: 2, name: '小李', hasPin: true),
      ];

  // 與正式站相同的 9 個服務項目
  @override
  Future<List<ServiceItem>> listServices() async => [
        for (final (i, n) in const [
          '精緻洗車', '泡沫洗車', '打蠟', '鍍膜', '美容保養',
          '內裝清潔', '引擎清洗', '黑油更換', '組合優惠A',
        ].indexed)
          ServiceItem(id: i + 1, name: n, price: 2500),
      ];
}

void main() {
  late _Api api;
  late ConsoleProvider console;

  Future<void> pump(WidgetTester tester) async {
    // 常見 10 吋平板橫放的邏輯解析度
    tester.view.physicalSize = const Size(1280, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final store = MemorySessionStore();
    final auth = AuthProvider(ApiClient(baseUrl: 'http://test'), store)
      ..username = 'staff1';
    console = ConsoleProvider(api, store, autoRefresh: false);
    await tester.pumpWidget(MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: auth),
        ChangeNotifierProvider.value(value: console),
        Provider<StaffApi>.value(value: api),
      ],
      child: const MaterialApp(home: ConsoleScreen()),
    ));
    await console.init();
    await tester.pump();
  }

  setUp(() {
    api = _Api()
      ..orders = [
        order(1, '09:00', OrderStatus.completed, amount: 300, paid: true),
        order(2, '10:00', OrderStatus.checkedIn, plate: 'BBB-2222'),
      ]
      ..reservations = [reservation(10, '09:30', OrderStatus.confirmed)];
  });

  testWidgets('平板尺寸下版面不溢出，顯示收款統計與三個分頁', (tester) async {
    await pump(tester);
    expect(tester.takeException(), isNull);
    expect(find.byKey(const Key('summary-cash-total')), findsOneWidget);
    expect(find.text('現場佇列（2）'), findsOneWidget);
    expect(find.text('全部（3）'), findsOneWidget);
    expect(find.byKey(const Key('mock-banner')), findsNothing);
  });

  testWidgets('右側結帳表單在平板上一個畫面放得下，不用往下滑', (tester) async {
    await pump(tester);
    final scroll = tester.state<ScrollableState>(find.descendant(
        of: find.byKey(const Key('order-form-scroll')),
        matching: find.byType(Scrollable)).first);
    expect(scroll.position.maxScrollExtent, 0);
    expect(find.text('組合優惠A'), findsOneWidget);
    // 結帳按鈕在畫面內
    final submit = tester.getRect(find.byKey(const Key('order-submit')));
    expect(submit.bottom, lessThanOrEqualTo(800));
  });

  testWidgets('新預約進來時線上預約分頁出現紅點，切過去就消失', (tester) async {
    await pump(tester);
    api.reservations = [
      reservation(10, '09:30', OrderStatus.confirmed),
      reservation(11, '12:00', OrderStatus.pending),
    ];
    await console.refresh();
    await tester.pump();
    expect(console.unseenReservations, 1);

    await tester.tap(find.text('線上預約（2）'));
    await tester.pumpAndSettle();
    expect(console.unseenReservations, 0);
  });

  testWidgets('選有 PIN 的操作人要輸入正確 PIN 才會切換', (tester) async {
    await pump(tester);
    await tester.tap(find.byKey(const Key('operator-dropdown')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('小李').last);
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('pin-input')), '0000');
    await tester.tap(find.byKey(const Key('pin-confirm')));
    await tester.pumpAndSettle();
    expect(console.operatorId, isNull);
    expect(find.text('PIN 碼錯誤'), findsOneWidget);

    await tester.tap(find.byKey(const Key('operator-dropdown')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('小李').last);
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('pin-input')), '1234');
    await tester.tap(find.byKey(const Key('pin-confirm')));
    await tester.pumpAndSettle();
    expect(console.operatorId, 2);
  });
}
