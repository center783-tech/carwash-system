import '../models/employee.dart';
import '../models/order.dart';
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
}

/// 員工與服務清單使用後端現有端點；/api/staff/** 為建議契約，後端尚未實作。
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
      'serviceId': o.serviceId,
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
}
