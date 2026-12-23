import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:staff_app/api/api_client.dart';
import 'package:staff_app/api/api_exception.dart';
import 'package:staff_app/api/mock_staff_api.dart';
import 'package:staff_app/api/staff_api.dart';
import 'package:staff_app/models/employee.dart';
import 'package:staff_app/models/order.dart';
import 'package:staff_app/models/reservation.dart';
import 'package:staff_app/models/reservation_cancel.dart';
import 'package:staff_app/providers/auth_provider.dart';
import 'package:staff_app/providers/console_provider.dart';
import 'package:staff_app/providers/session_store.dart';
import 'package:staff_app/screens/console_screen.dart';
import 'package:staff_app/screens/login_screen.dart';
import 'package:staff_app/theme.dart';
import 'package:staff_app/widgets/reservation_tile.dart';

import 'console_provider_test.dart' show FakeStaffApi;

OnlineReservation _r({
  int id = 10,
  OrderStatus status = OrderStatus.confirmed,
  bool paid = false,
  num auto = 0,
  num manual = 0,
  bool refunded = false,
  String? branch = '總店',
  String plate = 'RES-0001',
}) =>
    OnlineReservation(
      id: id,
      start: '10:00',
      end: '11:00',
      date: '2026-12-24',
      plateNumber: plate,
      memberName: '王小明',
      serviceName: '基本洗車',
      status: status,
      totalAmount: 1200,
      paid: paid,
      autoRefundAmount: auto,
      manualRefundAmount: manual,
      refunded: refunded,
      branchName: branch,
    );

const _timeout = ApiException('連線逾時，請檢查網路後重試', null, true);
const _offline = ApiException('無法連線到伺服器，請檢查網路', null, true);

/// 假後端：[server] 是伺服器上的最新資料，列表只回傳沒取消的。
class _Api extends FakeStaffApi {
  _Api(OnlineReservation r) : server = {r.id: r};

  final Map<int, OnlineReservation> server;
  final cancelled = <int>[];
  final operators = <int>[];
  int reads = 0;
  Object? readError;
  List<Employee> employees = const [
    Employee(id: 1, name: '小王'),
    Employee(id: 2, name: '小李', hasPin: true),
  ];

  /// 取消成功後的資料（款項可能在確認期間變動過）；不給就是單純已取消。
  OnlineReservation? cancelResult;

  /// 列表查詢在途中：先拍下當時的資料，放行後才回傳。
  Completer<void>? listGate;
  Completer<void>? readGate;

  /// 送出取消後才開始讀不到資料（中途斷線）。
  bool offlineAfterCancel = false;
  ApiException? cancelError;

  /// 後端其實處理完了，只是平板沒收到回應。
  bool cancelledAnyway = false;
  Completer<void>? gate;

  @override
  Future<List<Employee>> listEmployees() async => employees;

  @override
  Future<List<OnlineReservation>> todayReservations() async {
    if (readError != null) throw readError!;
    final rows = server.values
        .where((r) => r.status != OrderStatus.cancelled)
        .toList();
    if (listGate != null) await listGate!.future;
    return rows;
  }

  @override
  Future<OnlineReservation> getReservation(int id) async {
    reads++;
    if (readGate != null) await readGate!.future;
    if (readError != null) throw readError!;
    return server[id]!;
  }

  @override
  Future<OnlineReservation> cancelReservation(int id, int operatorId) async {
    cancelled.add(id);
    operators.add(operatorId);
    if (gate != null) await gate!.future;
    if (cancelError == null || cancelledAnyway) {
      server[id] =
          cancelResult ?? _r(id: id, status: OrderStatus.cancelled);
    }
    if (offlineAfterCancel) readError = _offline;
    if (cancelError != null) throw cancelError!;
    return server[id]!;
  }
}

class _Adapter implements HttpClientAdapter {
  final requests = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(RequestOptions options,
      Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    requests.add(options);
    return ResponseBody.fromString(
        jsonEncode({
          'code': 200,
          'data': {
            'id': 9,
            'reservationDate': '2026-12-24',
            'timeSlotStart': '10:00:00',
            'timeSlotEnd': '11:00:00',
            'status': 'CONFIRMED',
            'totalAmount': 1200,
            'paymentStatus': 'PAID',
            'autoRefundAmount': 1200.0,
            'manualRefundAmount': null,
            'branchName': '新竹店',
          },
        }),
        200,
        headers: {
          Headers.contentTypeHeader: ['application/json; charset=utf-8'],
        });
  }

  @override
  void close({bool force = false}) {}
}

void main() {
  late _Api api;
  late ConsoleProvider console;
  late MemorySessionStore store;

  const cancelKey = Key('reservation-cancel-10');
  const confirmKey = Key('confirm-cancel-reservation');
  const failedKey = Key('cancel-result-dialog');

  Future<void> pump(WidgetTester tester,
      {int? operatorId = 1, Size size = const Size(1280, 800)}) async {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    store = MemorySessionStore();
    final auth = AuthProvider(ApiClient(baseUrl: 'http://test'), store)
      ..username = 'staff1';
    console = ConsoleProvider(api, store, autoRefresh: false);
    await tester.pumpWidget(MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: auth),
        ChangeNotifierProvider.value(value: console),
        Provider<StaffApi>.value(value: api),
      ],
      child: MaterialApp(theme: buildTheme(), home: const ConsoleScreen()),
    ));
    await console.init();
    if (operatorId != null) await console.setOperator(operatorId);
    await tester.pump();
    await tester.tap(find.textContaining('線上預約（'));
    await tester.pumpAndSettle();
  }

  // 處理中有轉圈動畫，不能用 pumpAndSettle
  Future<void> settle(WidgetTester tester) async {
    for (var i = 0; i < 6; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> openConfirm(WidgetTester tester) async {
    await tester.tap(find.byKey(cancelKey));
    await settle(tester);
    expect(find.byKey(confirmKey), findsOneWidget);
  }

  Future<void> submit(WidgetTester tester) async {
    await openConfirm(tester);
    await tester.tap(find.byKey(confirmKey));
    await settle(tester);
  }

  group('顯示條件', () {
    test('待確認、已確認、施工中可取消，已完成與已取消不行', () {
      expect({
        for (final s in OrderStatus.values)
          if (_r(status: s).canCancel) s
      }, {OrderStatus.pending, OrderStatus.confirmed, OrderStatus.inProgress});
    });

    testWidgets('已完成、已取消與唯讀（歷史訂單）不顯示按鈕', (tester) async {
      Future<void> show(OnlineReservation r, VoidCallback? onCancel) =>
          tester.pumpWidget(MaterialApp(
              home: Scaffold(
                  body: ReservationTile(reservation: r, onCancel: onCancel))));
      for (final s in [OrderStatus.completed, OrderStatus.cancelled]) {
        await show(_r(status: s), () {});
        expect(find.byKey(cancelKey), findsNothing);
      }
      await show(_r(), null);
      expect(find.byKey(cancelKey), findsNothing);
      await show(_r(), () {});
      expect(find.byKey(cancelKey), findsOneWidget);
    });

    for (final (name, width, r) in [
      ('橫向、已付款', 735.0, _r(paid: true, auto: 1200)),
      ('橫向、待確認未付款', 735.0, _r(status: OrderStatus.pending)),
      ('直向、已付款', 447.0, _r(paid: true, auto: 1200)),
      ('直向、待確認未付款', 447.0, _r(status: OrderStatus.pending)),
    ]) {
      testWidgets('$name：按鈕夠大、不溢出，且和右側常用按鈕保持距離', (tester) async {
        tester.view.physicalSize = Size(width, 1000);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        await tester.pumpWidget(MaterialApp(
          theme: buildTheme(),
          home: Scaffold(
            body: ReservationTile(
              reservation: r,
              onAction: () {},
              onCollectCash: () {},
              onPhotos: () {},
              onCancel: () {},
            ),
          ),
        ));
        expect(tester.takeException(), isNull);
        final cancel = tester.getRect(find.byKey(cancelKey));
        final done =
            tester.getRect(find.byKey(const Key('reservation-action-10')));
        expect(cancel.height, greaterThanOrEqualTo(48));
        expect(cancel.width, greaterThanOrEqualTo(96));
        expect(done.left - cancel.right, greaterThanOrEqualTo(64));
        // 待確認未付款時多一顆「現場收款」：不重疊，上下也有間隔
        final collect = find.byKey(const Key('reservation-collect-10'));
        if (collect.evaluate().isNotEmpty) {
          expect(cancel.top - tester.getRect(collect).bottom,
              greaterThanOrEqualTo(8));
        }
      });
    }
  });

  group('文字', () {
    test('確認內容含客人、日期時段、車牌、金額與寄信說明；未付款不提退款', () {
      final lines = cancelDialogLines(_r());
      expect(lines, [
        '分店：總店',
        '客人：王小明',
        '時段：2026-12-24 10:00～11:00',
        '車牌：RES-0001',
        r'金額：NT$ 1,200',
        '取消後會寄信通知客人（客人沒有留 Email 就不會寄），且無法復原。',
      ]);
      expect(lines.join(), isNot(contains('退款')));
    });

    test('線上已付款：自動退款', () {
      expect(refundNotes(_r(paid: true, auto: 1200)),
          [r'已線上付款 NT$ 1,200，取消後會自動退款給客人。']);
    });

    test('現金已收款：由店家自行退款', () {
      expect(refundNotes(_r(paid: true, manual: 1200)),
          [r'已收款 NT$ 1,200，系統不會自動退款，需由店家自行退款給客人。']);
    });

    test('已付款但後端沒給退款金額：請店員先確認，不能當成沒付款', () {
      expect(refundNotes(_r(paid: true)).single, contains('請先到後台確認'));
    });
  });

  group('HTTP', () {
    test('沿用既有取消端點，且等待時間拉長到 60 秒', () async {
      final adapter = _Adapter();
      final http = HttpStaffApi(ApiClient(
          dio: Dio()..httpClientAdapter = adapter, baseUrl: 'http://test'));
      await http.cancelReservation(9, 2);
      final req = adapter.requests.single;
      expect(req.method, 'PUT');
      expect(req.uri.path, '/reservations/9/cancel');
      expect(req.data, {'operatedByEmployeeId': 2});
      expect(req.receiveTimeout, const Duration(seconds: 60));

      final r = await http.getReservation(9);
      expect(adapter.requests.last.receiveTimeout, const Duration(seconds: 15));
      expect(r.date, '2026-12-24');
      expect(r.autoRefundAmount, 1200);
      expect(r.manualRefundAmount, 0);
      expect(r.branchName, '新竹店');
    });

    test('後端沒給的欄位（null 或舊版後端）都有預設值', () {
      final r = OnlineReservation.fromJson(
          {'id': 1, 'status': 'PENDING', 'paymentStatus': 'UNPAID'});
      expect([r.date, r.branchName, r.refunded], ['', null, false]);
      expect([r.autoRefundAmount, r.manualRefundAmount], [0, 0]);
      expect(cancelDialogLines(r).join(), isNot(contains('分店')));
    });

    test('示範模式不可真的取消', () async {
      final adapter = _Adapter();
      final mock = MockStaffApi(HttpStaffApi(ApiClient(
          dio: Dio()..httpClientAdapter = adapter, baseUrl: 'http://test')));
      await expectLater(
          mock.cancelReservation(9, 1),
          throwsA(isA<ApiException>()
              .having((e) => e.message, 'message', contains('示範模式'))));
      expect(adapter.requests, isEmpty);
    });
  });

  group('操作流程', () {
    testWidgets('按返回不會取消，按鈕恢復可用', (tester) async {
      api = _Api(_r());
      await pump(tester);
      await openConfirm(tester);
      await tester.tap(find.text('返回'));
      await settle(tester);
      expect(api.cancelled, isEmpty);
      expect(console.busyReservationIds, isEmpty);
      await openConfirm(tester);
    });

    testWidgets('確認後取消，列表更新並提示', (tester) async {
      api = _Api(_r());
      await pump(tester);
      await submit(tester);
      expect(api.cancelled, [10]);
      expect(find.text('已取消預約'), findsOneWidget);
      expect(find.byKey(cancelKey), findsNothing);
      expect(console.reservations, isEmpty);
    });

    testWidgets('線上已付款成功後說明已辦理退款', (tester) async {
      api = _Api(_r(paid: true, auto: 1200));
      await pump(tester);
      await submit(tester);
      expect(find.text('已取消預約，並已辦理線上退款'), findsOneWidget);
    });

    testWidgets('確認視窗用最新資料：列表還是未付款，客人剛線上付款', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.server[10] = _r(paid: true, auto: 1200);
      await openConfirm(tester);
      expect(find.textContaining('取消後會自動退款給客人'), findsOneWidget);
    });

    testWidgets('最新狀態已完成：不能取消，更新那一筆', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.server[10] = _r(status: OrderStatus.completed, paid: true);
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.byKey(confirmKey), findsNothing);
      expect(find.text('這筆預約的狀態已改變，無法取消'), findsOneWidget);
      expect(api.cancelled, isEmpty);
      expect(find.byKey(cancelKey), findsNothing);
    });

    testWidgets('送出期間重複點擊只送一次，其他動作也停用', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))
        ..server[11] = _r(id: 11, plate: 'RES-0011')
        ..gate = Completer<void>();
      await pump(tester);
      await submit(tester);
      expect(find.text('處理中…'), findsOneWidget);
      await tester.tap(find.byKey(cancelKey), warnIfMissed: false);
      await tester.tap(find.byKey(const Key('reservation-cancel-11')),
          warnIfMissed: false);
      await tester.tap(find.byKey(const Key('reservation-action-10')),
          warnIfMissed: false);
      await settle(tester);
      expect(find.byKey(confirmKey), findsNothing);
      expect(api.cancelled, [10]);
      api.gate!.complete();
      await settle(tester);
      expect(api.cancelled, [10]);
      expect(console.reservations.map((r) => r.id), [11]);
    });

    testWidgets('較早送出的重新整理較晚回來，也不會讓已取消的預約重新出現', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.listGate = Completer<void>();
      final stale = console.refresh(); // 查詢已在途中，拿到的是取消前的資料
      await tester.pump();
      await submit(tester);
      api.listGate!.complete();
      await stale;
      await settle(tester);
      expect(api.cancelled, [10]);
      expect(console.reservations, isEmpty);
    });
  });

  group('確認視窗開著時款項變動', () {
    testWidgets('剛收了現金：成功後用需手動關閉的視窗提醒退現金', (tester) async {
      api = _Api(_r())
        ..cancelResult =
            _r(status: OrderStatus.cancelled, paid: true, manual: 1200);
      await pump(tester);
      await submit(tester);
      expect(find.text('RES-0001 預約已取消，請處理款項'), findsOneWidget);
      expect(find.textContaining(r'已收款 NT$ 1,200'), findsOneWidget);
      await tester.tapAt(const Offset(5, 5));
      await tester.pump(const Duration(seconds: 10));
      expect(find.byKey(failedKey), findsOneWidget);
      await tester.tap(find.text('我知道了'));
      await settle(tester);
      expect(find.byKey(failedKey), findsNothing);
      expect(console.reservations, isEmpty);
    });

    testWidgets('客人剛線上付款：成功後說明已自動退款', (tester) async {
      api = _Api(_r())
        ..cancelResult = _r(status: OrderStatus.cancelled, refunded: true);
      await pump(tester);
      await submit(tester);
      expect(find.byKey(failedKey), findsOneWidget);
      expect(find.textContaining('系統已自動退款'), findsOneWidget);
    });

    testWidgets('逾時後查到已取消，款項變動一樣要提醒', (tester) async {
      api = _Api(_r())
        ..cancelError = _timeout
        ..cancelledAnyway = true
        ..cancelResult =
            _r(status: OrderStatus.cancelled, paid: true, manual: 1200);
      await pump(tester);
      await submit(tester);
      expect(find.textContaining('請由店家退款給客人'), findsOneWidget);
    });

    testWidgets('確認時已說明過要退現金，不再重複跳視窗', (tester) async {
      api = _Api(_r(paid: true, manual: 1200))
        ..cancelResult =
            _r(status: OrderStatus.cancelled, paid: true, manual: 1200);
      await pump(tester);
      await submit(tester);
      expect(find.byKey(failedKey), findsNothing);
      expect(find.text('已取消預約'), findsOneWidget);
    });
  });

  group('登出或登入過期', () {
    // 401 由 ApiClient 通知 AuthProvider 登出，操作台換成登入畫面
    late AuthProvider auth;
    Future<void> pumpApp(WidgetTester tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      store = MemorySessionStore();
      auth = AuthProvider(ApiClient(baseUrl: 'http://test'), store)
        ..username = 'staff1'
        ..status = AuthStatus.loggedIn;
      await tester.pumpWidget(MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: auth),
          Provider<StaffApi>.value(value: api),
        ],
        child: MaterialApp(
          theme: buildTheme(),
          home: Consumer<AuthProvider>(
            builder: (_, a, _) => a.status == AuthStatus.loggedIn
                ? ChangeNotifierProvider(
                    create: (_) => console =
                        ConsoleProvider(api, store, autoRefresh: false)..init(),
                    child: const ConsoleScreen(),
                  )
                : const LoginScreen(),
          ),
        ),
      ));
      await tester.pumpAndSettle();
      await console.setOperator(1);
      await tester.tap(find.textContaining('線上預約（'));
      await tester.pumpAndSettle();
    }

    testWidgets('確認視窗開著時登出：視窗關閉，不送出取消', (tester) async {
      api = _Api(_r());
      await pumpApp(tester);
      await openConfirm(tester);
      await auth.logout();
      await settle(tester);
      expect(find.byType(LoginScreen), findsOneWidget);
      expect(find.byKey(confirmKey), findsNothing);
      expect(find.textContaining('取消沒有送出'), findsOneWidget);
      expect(api.cancelled, isEmpty);
    });

    testWidgets('選操作人時登出：名單也關閉', (tester) async {
      api = _Api(_r());
      await pumpApp(tester);
      await console.setOperator(null);
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.byKey(const Key('operator-picker')), findsOneWidget);
      await auth.logout();
      await settle(tester);
      expect(find.byKey(const Key('operator-picker')), findsNothing);
      expect(api.reads, 0);
    });

    testWidgets('查詢途中登出再換帳號：不會跳出舊的確認視窗', (tester) async {
      api = _Api(_r())..readGate = Completer<void>();
      await pumpApp(tester);
      await tester.tap(find.byKey(cancelKey));
      await tester.pump();
      await auth.logout();
      await settle(tester);
      auth.status = AuthStatus.loggedIn;
      auth.notifyListeners(); // ignore: invalid_use_of_protected_member, invalid_use_of_visible_for_testing_member
      await settle(tester);
      api.readGate!.complete();
      await settle(tester);
      expect(find.byType(ConsoleScreen), findsOneWidget);
      expect(find.byKey(confirmKey), findsNothing);
      expect(api.cancelled, isEmpty);
    });

    testWidgets('送出途中登出：結果失敗仍要提示，但不用新登入重查', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))
        ..gate = Completer<void>()
        ..cancelError = _timeout;
      await pumpApp(tester);
      await submit(tester);
      final reads = api.reads;
      await auth.logout();
      await settle(tester);
      api.gate!.complete();
      await settle(tester);
      expect(find.byKey(failedKey), findsOneWidget);
      expect(api.reads, reads);
    });

    testWidgets('送出時 401：顯示登入已過期，不提退款也不重查', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))
        ..cancelError = const ApiException('請先登入或 Token 已失效', 401);
      await pump(tester);
      await submit(tester);
      expect(find.textContaining('登入已過期'), findsOneWidget);
      expect(find.textContaining('退款可能沒有成功'), findsNothing);
      expect(api.reads, 1);
    });

    testWidgets('查詢時 401：顯示登入已過期', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.readError = const ApiException('請先登入或 Token 已失效', 401);
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.textContaining('登入已過期'), findsOneWidget);
      expect(api.cancelled, isEmpty);
    });
  });

  group('操作人', () {
    testWidgets('送出目前選定的操作人，換人後送新的那位；已選定時不再要 PIN', (tester) async {
      api = _Api(_r())..server[11] = _r(id: 11, plate: 'RES-0011');
      await pump(tester);
      await submit(tester);
      await console.setOperator(2); // 小李有設定 PIN
      await tester.pump();
      await tester.tap(find.byKey(const Key('reservation-cancel-11')));
      await settle(tester);
      expect(find.byKey(const Key('pin-input')), findsNothing);
      await tester.tap(find.byKey(confirmKey));
      await settle(tester);
      expect(api.cancelled, [10, 11]);
      expect(api.operators, [1, 2]);
    });

    testWidgets('操作人已離職：請店員重新選人，不自動重送', (tester) async {
      api = _Api(_r(paid: true, auto: 1200));
      await pump(tester);
      api
        ..employees = const [Employee(id: 3, name: '小陳')]
        ..cancelError = const ApiException('操作人不存在或已離職，請重新選擇操作人', 400);
      await submit(tester);
      expect(find.textContaining('操作人不存在或已離職'), findsOneWidget);
      expect(find.textContaining('退款可能沒有成功'), findsNothing);
      expect(api.cancelled, [10]);
      expect(console.operatorId, isNull);
      await tester.tap(find.text('我知道了'));
      await settle(tester);

      // 再按一次要先選人，名單已是最新的
      api.cancelError = null;
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      await tester.tap(find.descendant(
          of: find.byKey(const Key('operator-picker')),
          matching: find.text('小陳')));
      await settle(tester);
      await tester.tap(find.byKey(confirmKey));
      await settle(tester);
      expect(api.operators, [1, 3]);
    });

    testWidgets('還沒選操作人：先選人，不選就不取消', (tester) async {
      api = _Api(_r());
      await pump(tester, operatorId: null);
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.byKey(const Key('operator-picker')), findsOneWidget);
      await tester.tapAt(const Offset(5, 5));
      await settle(tester);
      expect(find.text('請先選擇操作人'), findsOneWidget);
      expect(find.byKey(confirmKey), findsNothing);
      expect(console.busyReservationIds, isEmpty);
    });

    testWidgets('有 PIN 的操作人：輸入錯誤不能取消，正確才進到確認', (tester) async {
      api = _Api(_r());
      await pump(tester, operatorId: null);
      Future<void> pick(String pin) async {
        await tester.tap(find.byKey(cancelKey));
        await settle(tester);
        await tester.tap(find.descendant(
            of: find.byKey(const Key('operator-picker')),
            matching: find.text('小李')));
        await settle(tester);
        await tester.enterText(find.byKey(const Key('pin-input')), pin);
        await tester.tap(find.byKey(const Key('pin-confirm')));
        await settle(tester);
      }

      await pick('0000');
      expect(find.text('PIN 碼錯誤'), findsOneWidget);
      expect(find.byKey(confirmKey), findsNothing);
      await pick('1234');
      expect(find.byKey(confirmKey), findsOneWidget);
      expect(console.operatorId, 2);
      expect(api.cancelled, isEmpty);
    });
  });

  group('失敗', () {
    testWidgets('離線：不送出、不進離線暫存，恢復連線也不會自動補送', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.readError = _offline;
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.byKey(confirmKey), findsNothing);
      expect(find.textContaining('無法連線到伺服器'), findsWidgets);
      expect(console.pendingOrders, isEmpty);
      api.readError = null;
      await console.refresh();
      await tester.pump();
      expect(api.cancelled, isEmpty);
      expect(console.reservations.single.id, 10);
    });

    testWidgets('逾時又讀不到狀態：請店員重新整理確認，不自動重送', (tester) async {
      api = _Api(_r())
        ..cancelError = _timeout
        ..offlineAfterCancel = true;
      await pump(tester);
      await submit(tester);
      expect(find.byKey(failedKey), findsOneWidget);
      expect(find.textContaining('沒有收到伺服器的處理結果'), findsOneWidget);
      expect(find.textContaining('重新整理'), findsOneWidget);
      expect(find.textContaining('退款'), findsNothing);
      await tester.tap(find.text('我知道了'));
      await settle(tester);
      api.readError = null;
      await console.refresh();
      expect(api.cancelled, [10]);
      expect(console.pendingOrders, isEmpty);
    });

    testWidgets('逾時後重查仍未取消：說明可能還在處理，不說成確定沒取消', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))..cancelError = _timeout;
      await pump(tester);
      await submit(tester);
      expect(find.textContaining('系統目前仍顯示未取消，但可能還在處理中'), findsOneWidget);
      expect(find.text('這筆預約目前沒有取消。'), findsNothing);
      expect(find.text('RES-0001 尚未確認取消結果'), findsOneWidget);
      expect(find.textContaining('退款可能沒有成功'), findsOneWidget);
      expect(api.cancelled, [10]);
    });

    testWidgets('重查或查詢發生非預期錯誤，一樣有提示並解除鎖定', (tester) async {
      api = _Api(_r());
      await pump(tester);
      api.readError = TypeError();
      await tester.tap(find.byKey(cancelKey));
      await settle(tester);
      expect(find.textContaining('讀不到這筆預約'), findsOneWidget);
      expect(console.busyReservationIds, isEmpty);

      api
        ..readError = null
        ..readGate = Completer<void>()
        ..cancelError = _timeout;
      await tester.pump(const Duration(seconds: 5));
      await tester.tap(find.byKey(cancelKey));
      api.readGate!.complete();
      await settle(tester);
      api.gate = Completer<void>();
      await tester.tap(find.byKey(confirmKey));
      await settle(tester);
      api.readError = TypeError();
      api.gate!.complete();
      await settle(tester);
      expect(find.byKey(failedKey), findsOneWidget);
      expect(find.textContaining('無法確認這筆預約目前的狀態'), findsOneWidget);
      expect(console.busyReservationIds, isEmpty);
    });

    test('後端明確拒絕時，不說退款可能沒成功', () {
      final paid = _r(paid: true, auto: 1200);
      final done = _r(status: OrderStatus.completed, paid: true, auto: 1200);
      for (final lines in [
        failureLines(const ApiException('只能操作自己分店的資料', 403), paid, paid),
        failureLines(const ApiException('請先登入', 401), paid, null),
        failureLines(const ApiException('已完成的預約無法取消', 400), paid, done),
      ]) {
        expect(lines.join(), isNot(contains('退款')));
      }
      expect(failureLines(const ApiException('退款失敗', 400), paid, paid).join(),
          contains('退款可能沒有成功'));
    });

    testWidgets('逾時但後端已取消：顯示已取消並更新列表', (tester) async {
      api = _Api(_r())
        ..cancelError = _timeout
        ..cancelledAnyway = true;
      await pump(tester);
      await submit(tester);
      expect(find.byKey(failedKey), findsNothing);
      expect(find.text('這筆預約已取消'), findsOneWidget);
      expect(console.reservations, isEmpty);
    });

    testWidgets('退款失敗：視窗點旁邊不會關，要手動關閉，預約保留', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))
        ..cancelError = const ApiException('退款失敗，請稍後再試', 400);
      await pump(tester);
      await submit(tester);
      expect(find.text('退款失敗，請稍後再試'), findsOneWidget);
      expect(find.text('RES-0001 取消沒有完成'), findsOneWidget);
      expect(find.text('這筆預約目前沒有取消。'), findsOneWidget);
      expect(find.textContaining('請先到金流後台確認'), findsOneWidget);
      await tester.tapAt(const Offset(5, 5));
      await tester.pump(const Duration(seconds: 10));
      expect(find.byKey(failedKey), findsOneWidget);
      await tester.tap(find.text('我知道了'));
      await settle(tester);
      expect(find.byKey(failedKey), findsNothing);
      expect(find.byKey(cancelKey), findsOneWidget);
      expect(api.cancelled, [10]);
    });

    testWidgets('處理期間列表變空，失敗視窗仍會出現', (tester) async {
      api = _Api(_r(paid: true, auto: 1200))
        ..gate = Completer<void>()
        ..cancelError = _timeout
        ..offlineAfterCancel = true;
      await pump(tester);
      await submit(tester);
      final row = api.server.remove(10)!;
      await console.refresh();
      await settle(tester);
      expect(find.byKey(cancelKey), findsNothing);
      api.server[10] = row;
      api.gate!.complete();
      await settle(tester);
      expect(find.byKey(failedKey), findsOneWidget);
    });

    testWidgets('分店不符：顯示後端訊息，預約不變', (tester) async {
      api = _Api(_r())
        ..cancelError = const ApiException('只能操作自己分店的資料', 403);
      await pump(tester);
      await submit(tester);
      expect(find.text('只能操作自己分店的資料'), findsOneWidget);
      expect(find.text('這筆預約目前沒有取消。'), findsOneWidget);
      expect(console.reservations.single.status, OrderStatus.confirmed);
    });

    test('閘道逾時（504 沒有後端訊息）也視為沒有收到結果', () {
      final lines = failureLines(
          const ApiException('伺服器錯誤（504）', 504), _r(), _r());
      expect(lines.first, contains('沒有收到伺服器的處理結果'));
      expect(lines.join(), contains('重新整理'));
    });
  });
}
