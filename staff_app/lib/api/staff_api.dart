import '../models/employee.dart';
import '../models/order.dart';
import '../models/reservation.dart';
import '../models/service_item.dart';
import 'api_client.dart';

abstract class StaffApi {
  Future<List<Employee>> listEmployees();
  Future<List<ServiceItem>> listServices();
  Future<List<Order>> todayOrders();
  Future<void> updateStatus(int orderId, OrderStatus status, int operatorId);

  /// 建立訂單並回傳訂單 id。
  Future<int> createOrder(NewOrder order, int operatorId);
  Future<void> pay(int orderId, PayMethod method, num amount, int operatorId);

  /// 修改車牌、服務項目、負責員工。
  Future<void> updateOrder(int orderId,
      {required String plateNumber,
      required List<int> serviceIds,
      int? employeeId,
      required int operatorId});
  Future<void> deleteOrder(int orderId, int operatorId);

  // 線上預約：使用後端既有的預約／付款端點。
  Future<List<OnlineReservation>> todayReservations();
  Future<void> confirmReservation(int id);
  Future<void> collectReservationCash(int id);
  Future<void> completeReservation(int id);
}

/// 員工、服務清單與線上預約使用後端既有端點；/api/staff/** 為現場訂單端點。
class HttpStaffApi implements StaffApi {
  HttpStaffApi(this._client);
  final ApiClient _client;

  @override
  Future<List<Employee>> listEmployees() async {
    final data = await _client.get('/employees') as List;
    return data
        .map((e) => Employee.fromJson(e as Map<String, dynamic>))
        .where((e) => e.active)
        .toList();
  }

  @override
  Future<List<ServiceItem>> listServices() async {
    final data = await _client.get('/services') as List;
    return data
        .map((e) => ServiceItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  @override
  Future<List<Order>> todayOrders() async {
    final data = await _client.get('/staff/orders/today') as List;
    final list =
        data.map((e) => Order.fromJson(e as Map<String, dynamic>)).toList();
    list.sort((a, b) => a.time.compareTo(b.time));
    return list;
  }

  @override
  Future<void> updateStatus(int orderId, OrderStatus status, int operatorId) =>
      _client.patch('/staff/orders/$orderId/status', data: {
        'status': status.code,
        'operatedByEmployeeId': operatorId,
      });

  @override
  Future<int> createOrder(NewOrder o, int operatorId) async {
    final data = await _client.post('/staff/orders', data: {
      'plateNumber': o.plateNumber,
      if (o.phone != null) 'phone': o.phone,
      'serviceIds': o.serviceIds,
      if (o.employeeId != null) 'employeeId': o.employeeId,
      'discountAmount': o.discount,
      'operatedByEmployeeId': operatorId,
    });
    return ((data as Map)['id'] as num).toInt();
  }

  @override
  Future<void> pay(int orderId, PayMethod method, num amount, int operatorId) =>
      _client.post('/staff/orders/$orderId/payment', data: {
        'method': method.code,
        'amount': amount,
        'operatedByEmployeeId': operatorId,
      });

  @override
  Future<void> updateOrder(int orderId,
          {required String plateNumber,
          required List<int> serviceIds,
          int? employeeId,
          required int operatorId}) =>
      _client.patch('/staff/orders/$orderId', data: {
        'plateNumber': plateNumber,
        'serviceIds': serviceIds,
        'employeeId': employeeId,
        'operatedByEmployeeId': operatorId,
      });

  @override
  Future<void> deleteOrder(int orderId, int operatorId) =>
      _client.delete('/staff/orders/$orderId',
          data: {'operatedByEmployeeId': operatorId});

  @override
  Future<List<OnlineReservation>> todayReservations() async {
    final d = DateTime.now();
    final today = '${d.year.toString().padLeft(4, '0')}-'
        '${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
    final data = await _client.get('/reservations/by-date-range',
        query: {'startDate': today, 'endDate': today}) as List;
    final list = data
        .map((e) => OnlineReservation.fromJson(e as Map<String, dynamic>))
        .where((r) => r.status != OrderStatus.cancelled)
        .toList();
    list.sort((a, b) => a.start.compareTo(b.start));
    return list;
  }

  @override
  Future<void> confirmReservation(int id) =>
      _client.put('/reservations/$id/confirm');

  @override
  Future<void> collectReservationCash(int id) =>
      _client.post('/payments/reservations/$id/cash/collect');

  @override
  Future<void> completeReservation(int id) =>
      _client.put('/reservations/$id/complete');
}
