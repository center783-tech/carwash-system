import 'package:flutter/material.dart' show DateUtils;

import '../models/availability.dart';
import '../models/customer.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/reservation.dart';
import '../models/service_item.dart';
import 'api_exception.dart';
import 'staff_api.dart';

/// 後端 /api/staff/** 完成前使用：員工、服務清單走真實 API，
/// 佇列／建單／收款以記憶體模擬。
class MockStaffApi implements StaffApi {
  MockStaffApi(this._real);
  final StaffApi _real;

  int _nextId = 100;
  List<ServiceItem> _services = const [];
  final List<Order> _orders = [
    const Order(id: 1, time: '09:00', plateNumber: 'ABC-1234', walkIn: false, serviceName: '基本洗車', status: OrderStatus.completed, employeeName: '小王'),
    const Order(id: 2, time: '10:30', plateNumber: 'KLM-5521', walkIn: false, serviceName: '內裝清潔', status: OrderStatus.inProgress, employeeName: '小李'),
    const Order(id: 3, time: '11:00', plateNumber: 'BKR-8830', walkIn: false, serviceName: '基本洗車', status: OrderStatus.confirmed),
    const Order(id: 4, time: '13:30', plateNumber: 'NTP-0912', walkIn: true, serviceName: '鍍膜', status: OrderStatus.checkedIn, employeeName: '小王'),
  ];

  @override
  Future<List<Employee>> listEmployees() => _real.listEmployees();

  @override
  Future<void> verifyPin(int employeeId, String pin) =>
      _real.verifyPin(employeeId, pin);

  @override
  Future<List<ServiceItem>> listServices() async =>
      _services = await _real.listServices();

  @override
  Future<List<Order>> todayOrders() async {
    await _delay();
    return [..._orders]..sort((a, b) => a.time.compareTo(b.time));
  }

  /// 模擬資料只有今天的訂單。
  @override
  Future<List<Order>> ordersOn(DateTime date) =>
      DateUtils.isSameDay(date, DateTime.now())
          ? todayOrders()
          : Future.value(const <Order>[]);

  @override
  Future<void> updateStatus(
      int orderId, OrderStatus status, int operatorId) async {
    await _delay();
    final i = _orders.indexWhere((o) => o.id == orderId);
    if (i < 0) throw const ApiException('找不到訂單', 404);
    _orders[i] = _orders[i].copyWith(status: status);
  }

  @override
  Future<int> createOrder(NewOrder o, int operatorId) async {
    await _delay();
    final id = _nextId++;
    final now = DateTime.now();
    _orders.add(Order(
      id: id,
      time:
          '${now.hour.toString().padLeft(2, '0')}:${now.minute.toString().padLeft(2, '0')}',
      plateNumber: o.plateNumber,
      walkIn: true,
      serviceIds: o.serviceIds,
      serviceName: _names(o.serviceIds),
      status: OrderStatus.checkedIn,
    ));
    return id;
  }

  @override
  Future<void> pay(int orderId, PayMethod method, num amount, int operatorId) =>
      _delay();

  @override
  Future<void> updateOrder(int orderId,
      {required String plateNumber,
      required List<int> serviceIds,
      int? employeeId,
      required int operatorId,
      bool force = false}) async {
    await _delay();
    final i = _orders.indexWhere((o) => o.id == orderId);
    if (i < 0) throw const ApiException('找不到訂單', 404);
    final emp = employeeId == null
        ? const <Employee>[]
        : (await _real.listEmployees()).where((e) => e.id == employeeId);
    _orders[i] = _orders[i].copyWith(
      plateNumber: plateNumber,
      serviceIds: serviceIds,
      serviceName: _names(serviceIds),
      employeeId: employeeId,
      employeeName: emp.isEmpty ? null : emp.first.name,
    );
  }

  /// 模擬資料：一個 3 車位的停車區，沒有人在忙。
  @override
  Future<StaffAvailability> availability(List<int> serviceIds) async {
    final active = _orders.where((o) => !o.finished).length;
    return StaffAvailability(end: '--:--', zones: [
      ZoneAvailability(id: 1, name: '示範區', capacity: 3, available: (3 - active).clamp(0, 3)),
    ]);
  }

  @override
  Future<CustomerInfo> lookupCustomer({String? plate, String? phone}) async =>
      CustomerInfo(
          visitCount: _orders.where((o) => o.plateNumber == plate).length);

  @override
  Future<void> deleteOrder(int orderId, int operatorId) async {
    await _delay();
    _orders.removeWhere((o) => o.id == orderId);
  }

  // 線上預約有真實端點，直接轉給真實 API。
  @override
  Future<List<OnlineReservation>> todayReservations() =>
      _real.todayReservations();
  @override
  Future<List<OnlineReservation>> reservationsOn(DateTime date) =>
      _real.reservationsOn(date);
  @override
  Future<void> confirmReservation(int id) => _real.confirmReservation(id);
  @override
  Future<void> collectReservationCash(int id) =>
      _real.collectReservationCash(id);
  @override
  Future<void> completeReservation(int id) => _real.completeReservation(id);
  @override
  Future<OnlineReservation> getReservation(int id) => _real.getReservation(id);
  /// 取消無法復原（會退款、寄信），示範模式不轉給真實 API。
  @override
  Future<OnlineReservation> cancelReservation(int id, int operatorId) async =>
      throw const ApiException('示範模式不可取消預約', 403);

  String _names(List<int> ids) => ids
      .map((id) => _services.where((s) => s.id == id).map((s) => s.name).firstOrNull ?? '服務 #$id')
      .join('、');

  Future<void> _delay() =>
      Future<void>.delayed(const Duration(milliseconds: 250));
}
