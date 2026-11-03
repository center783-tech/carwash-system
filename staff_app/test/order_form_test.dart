import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/pricing.dart';
import 'package:staff_app/models/service_item.dart';
import 'package:staff_app/widgets/order_form.dart';

const _services = [
  ServiceItem(id: 1, name: '基本洗車', price: 300),
  ServiceItem(id: 2, name: '鍍膜', price: 1500),
];
const _employees = [Employee(id: 1, name: '小王')];

Widget _host(SubmitOrder onSubmit) => MaterialApp(
      home: Scaffold(
        body: OrderForm(
            services: _services, employees: _employees, onSubmit: onSubmit),
      ),
    );

String _amountText(WidgetTester t) =>
    t.widget<Text>(find.byKey(const Key('amount-text'))).data!;

void _tall(WidgetTester t) {
  t.view.physicalSize = const Size(900, 2400);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
}

void main() {
  group('calcAmount', () {
    test('價格減折扣', () => expect(calcAmount(300, 50), 250));
    test('無折扣', () => expect(calcAmount(300, 0), 300));
    test('折扣大於價格時為 0', () => expect(calcAmount(300, 500), 0));
    test('折扣等於價格時為 0', () => expect(calcAmount(300, 300), 0));
  });

  testWidgets('應收金額隨服務與折扣即時更新，且不小於 0', (tester) async {
    _tall(tester);
    await tester.pumpWidget(_host((_) async => null));
    expect(_amountText(tester), 'NT\$ 0');

    await tester.tap(find.text('鍍膜'));
    await tester.pump();
    expect(_amountText(tester), 'NT\$ 1,500');

    await tester.enterText(find.byKey(const Key('discount-field')), '200');
    await tester.pump();
    expect(_amountText(tester), 'NT\$ 1,300');

    await tester.enterText(find.byKey(const Key('discount-field')), '9999');
    await tester.pump();
    expect(_amountText(tester), 'NT\$ 0');
  });

  testWidgets('車牌與服務為必填', (tester) async {
    _tall(tester);
    var calls = 0;
    await tester.pumpWidget(_host((_) async {
      calls++;
      return null;
    }));
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pump();
    expect(find.text('請輸入車牌'), findsOneWidget);
    expect(find.text('請至少選擇一項服務'), findsOneWidget);
    expect(calls, 0);
  });

  testWidgets('服務可複選，金額加總，再點一次取消', (tester) async {
    _tall(tester);
    NewOrder? sent;
    await tester.pumpWidget(_host((o) async {
      sent = o;
      return null;
    }));
    await tester.enterText(find.byKey(const Key('plate-field')), 'abc-123');
    await tester.tap(find.byKey(const Key('service-1')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('service-2')));
    await tester.pump();
    expect(_amountText(tester), 'NT\$ 1,800');

    await tester.tap(find.byKey(const Key('service-1')));
    await tester.pump();
    expect(_amountText(tester), 'NT\$ 1,500');

    await tester.tap(find.byKey(const Key('service-1')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pumpAndSettle();
    expect(sent!.serviceIds, [1, 2]);
    expect(sent!.amount, 1800);
  });

  testWidgets('送出中按鈕停用，不會重複送單', (tester) async {
    _tall(tester);
    final completer = Completer<String?>();
    var calls = 0;
    NewOrder? sent;
    await tester.pumpWidget(_host((o) {
      calls++;
      sent = o;
      return completer.future;
    }));

    await tester.enterText(find.byKey(const Key('plate-field')), 'abc-123');
    await tester.tap(find.text('基本洗車'));
    await tester.pump();

    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')), warnIfMissed: false);
    await tester.pump();

    expect(calls, 1);
    expect(sent!.plateNumber, 'ABC-123');
    expect(sent!.amount, 300);
    expect(
        tester
            .widget<FilledButton>(find.byKey(const Key('order-submit')))
            .onPressed,
        isNull);

    completer.complete(null);
    await tester.pumpAndSettle();
    // 成功後表單清空
    expect(tester.widget<TextField>(find.byKey(const Key('plate-field'))).controller!.text, isEmpty);
    expect(_amountText(tester), 'NT\$ 0');
  });

  testWidgets('失敗時顯示後端錯誤訊息並保留表單', (tester) async {
    _tall(tester);
    await tester.pumpWidget(_host((_) async => '該時段已額滿'));
    await tester.enterText(find.byKey(const Key('plate-field')), 'ABC-123');
    await tester.tap(find.text('基本洗車'));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pumpAndSettle();
    expect(find.text('該時段已額滿'), findsOneWidget);
    expect(_amountText(tester), 'NT\$ 300');
  });
}
