import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/models/availability.dart';
import 'package:staff_app/models/customer.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/plate.dart';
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
    await tester.enterText(find.byKey(const Key('plate-field')), 'abc1234');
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

    await tester.enterText(find.byKey(const Key('plate-field')), 'abc1234');
    await tester.tap(find.text('基本洗車'));
    await tester.pump();

    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')), warnIfMissed: false);
    await tester.pump();

    expect(calls, 1);
    expect(sent!.plateNumber, 'ABC-1234');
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

  group('車牌自動補連字號（與 Web 相同）', () {
    test('新式：英文滿 3 碼補 -，數字最多 4 碼', () {
      expect(formatPlateInput('ab', PlateType.newStyle), 'AB');
      expect(formatPlateInput('abc', PlateType.newStyle), 'ABC-');
      expect(formatPlateInput('abc12345', PlateType.newStyle), 'ABC-1234');
      expect(formatPlateInput('abc-1x2', PlateType.newStyle), 'ABC-12');
    });
    test('舊式：英文數字交界補 -，英文或數字在前都可以', () {
      expect(formatPlateInput('ab1234', PlateType.oldStyle), 'AB-1234');
      expect(formatPlateInput('1234ab', PlateType.oldStyle), '1234-AB');
      expect(formatPlateInput('abc', PlateType.oldStyle), 'ABC');
      expect(formatPlateInput('-', PlateType.oldStyle), '');
    });
    test('格式驗證', () {
      expect(validatePlate('ABC-1234', PlateType.newStyle), isNull);
      expect(validatePlate('ABC-123', PlateType.newStyle), isNotNull);
      expect(validatePlate('ABC-123', PlateType.oldStyle), isNull);
      expect(validatePlate('1234-AB', PlateType.oldStyle), isNull);
      expect(validatePlate('', PlateType.oldStyle), '請輸入車牌');
    });
  });

  testWidgets('輸入車牌時自動補 -，刪除時可以刪掉 -', (tester) async {
    _tall(tester);
    await tester.pumpWidget(_host((_) async => null));
    final field = find.byKey(const Key('plate-field'));
    String plate() => tester.widget<TextField>(field).controller!.text;

    await tester.enterText(field, 'abc');
    expect(plate(), 'ABC-');
    await tester.enterText(field, 'ABC');
    expect(plate(), 'AB');

    // 切換舊式會清空車牌
    await tester.enterText(field, 'abc1234');
    await tester.tap(find.text('舊式車牌'));
    await tester.pump();
    expect(plate(), isEmpty);
    await tester.enterText(field, '1234ab');
    expect(plate(), '1234-AB');
  });

  testWidgets('新式車牌格式不符時不能送出', (tester) async {
    _tall(tester);
    var calls = 0;
    await tester.pumpWidget(_host((_) async {
      calls++;
      return null;
    }));
    await tester.enterText(find.byKey(const Key('plate-field')), 'abc12');
    await tester.tap(find.text('基本洗車'));
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pump();
    expect(find.textContaining('新式車牌須為'), findsOneWidget);
    expect(calls, 0);
  });

  testWidgets('車牌與電話固定在上方，捲動服務清單時不會被捲走', (tester) async {
    tester.view.physicalSize = const Size(500, 500);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_host((_) async => null));
    final before = tester.getTopLeft(find.byKey(const Key('plate-field')));
    await tester.drag(find.text('服務項目（可複選）'), const Offset(0, -300));
    await tester.pumpAndSettle();
    expect(tester.getTopLeft(find.byKey(const Key('plate-field'))), before);
    expect(find.byKey(const Key('phone-field')), findsOneWidget);
  });

  testWidgets('失敗時顯示後端錯誤訊息並保留表單', (tester) async {
    _tall(tester);
    await tester.pumpWidget(_host((_) async => '該時段已額滿'));
    await tester.enterText(find.byKey(const Key('plate-field')), 'ABC1234');
    await tester.tap(find.text('基本洗車'));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pumpAndSettle();
    expect(find.text('該時段已額滿'), findsOneWidget);
    expect(_amountText(tester), 'NT\$ 300');
  });
  testWidgets('顯示各停車區剩餘車位，可指定停車區並帶入訂單', (tester) async {
    _tall(tester);
    NewOrder? sent;
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: OrderForm(
          services: _services,
          employees: _employees,
          onSubmit: (o) async {
            sent = o;
            return null;
          },
          loadAvailability: (_) async => const StaffAvailability(
            end: '15:30',
            zones: [
              ZoneAvailability(id: 1, name: 'A區', capacity: 2, available: 0),
              ZoneAvailability(id: 2, name: 'B區', capacity: 2, available: 1),
            ],
            busyEmployeeIds: {1},
          ),
        ),
      ),
    ));
    await tester.pumpAndSettle();
    expect(find.text('A區・已滿'), findsOneWidget);
    expect(find.text('B區・剩 1'), findsOneWidget);

    await tester.enterText(find.byKey(const Key('plate-field')), 'abc1234');
    await tester.tap(find.byKey(const Key('service-1')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('zone-2')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pumpAndSettle();
    expect(sent!.zoneId, 2);
  });

  testWidgets('車牌對到會員時顯示會員卡並帶 memberId', (tester) async {
    _tall(tester);
    NewOrder? sent;
    String? lookedUp;
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: OrderForm(
          services: _services,
          employees: _employees,
          onSubmit: (o) async {
            sent = o;
            return null;
          },
          lookupCustomer: (plate, phone) async {
            lookedUp = plate;
            return const CustomerInfo(
                memberId: 7, memberName: '王小美', memberPhone: '0912345678',
                lineBound: true, visitCount: 3);
          },
        ),
      ),
    ));
    await tester.enterText(find.byKey(const Key('plate-field')), 'abc1234');
    await tester.pump(const Duration(milliseconds: 600));
    await tester.pumpAndSettle();
    expect(lookedUp, 'ABC-1234');
    expect(find.byKey(const Key('customer-card')), findsOneWidget);
    expect(find.textContaining('會員 王小美'), findsOneWidget);
    expect(find.textContaining('第 4 次來店'), findsOneWidget);

    await tester.tap(find.byKey(const Key('fill-member-phone')));
    await tester.pump();
    expect(tester.widget<TextField>(find.byKey(const Key('phone-field'))).controller!.text,
        '0912345678');

    await tester.tap(find.byKey(const Key('service-1')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('order-submit')));
    await tester.pumpAndSettle();
    expect(sent!.memberId, 7);
  });
}
