import '../models/availability.dart';
import '../models/customer.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/reservation.dart';
import '../models/service_item.dart';
import 'api_client.dart';

abstract class StaffApi {
  Future<List<Employee>> listEmployees();
  Future<List<ServiceItem>> listServices();

  /// 驗證操作人 PIN 碼，錯誤時丟 ApiException。
  Future<void> verifyPin(int employeeId, String pin);

  Future<List<Order>> todayOrders();

  /// 指定日期的現場訂單（歷史訂單用）。
  Future<List<Order>> ordersOn(DateTime date);
  Future<void> updateStatus(int orderId, OrderStatus status, int operatorId);

  /// 建立訂單並回傳訂單 id。
  /// 車位已滿或員工正在忙時丟 needsConfirm 的 ApiException（409），確認後帶 force 重送；
  /// 同一個 clientRequestId 重送只會建立一次。
  Future<int> createOrder(NewOrder order, int operatorId);

  /// 從現在開始做這些服務，各停車區剩幾個車位、哪些員工正在忙。
  Future<StaffAvailability> availability(List<int> serviceIds);

  /// 用車牌／電話查現場客人是不是會員、來過幾次。
  Future<CustomerInfo> lookupCustomer({String? plate, String? phone});
  Future<void> pay(int orderId, PayMethod method, num amount, int operatorId);

  /// 修改車牌、服務項目、負責員工。
  Future<void> updateOrder(int orderId,
      {required String plateNumber,
      required List<int> serviceIds,
      int? employeeId,
      required int operatorId,
      bool force = false});
  Future<void> deleteOrder(int orderId, int operatorId);

  // 線上預約：使用後端既有的預約／付款端點。
  Future<List<OnlineReservation>> todayReservations();
  Future<List<OnlineReservation>> reservationsOn(DateTime date);
  Future<void> confirmReservation(int id);
  Future<void> collectReservationCash(int id);
  Future<void> completeReservation(int id);
  Future<OnlineReservation> getReservation(int id);

  /// 店家取消預約並記錄操作人；線上已付款的由後端一併退款。回傳取消後的預約。
  Future<OnlineReservation> cancelReservation(int id, int operatorId);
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
  Future<void> verifyPin(int employeeId, String pin) =>
      _client.post('/staff/operators/$employeeId/verify-pin', data: {'pin': pin});

  @override
  Future<List<Order>> todayOrders() async =>
      _parseOrders(await _client.get('/staff/orders/today') as List);

  @override
  Future<List<Order>> ordersOn(DateTime date) async => _parseOrders(
      await _client.get('/staff/orders', query: {'date': _ymd(date)}) as List);

  static List<Order> _parseOrders(List data) {
    final list =
        data.map((e) => Order.fromJson(e as Map<String, dynamic>)).toList();
    list.sort((a, b) => a.time.compareTo(b.time));
    return list;
  }

  static String _ymd(DateTime d) => '${d.year.toString().padLeft(4, '0')}-'
      '${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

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
      if (o.zoneId != null) 'zoneId': o.zoneId,
      if (o.memberId != null) 'memberId': o.memberId,
      if (o.force) 'force': true,
      if (o.clientRequestId != null) 'clientRequestId': o.clientRequestId,
      if (o.orderedAt != null) 'orderedAt': _localDateTime(o.orderedAt!),
    });
    return ((data as Map)['id'] as num).toInt();
  }

  /// 後端 LocalDateTime 格式 yyyy-MM-ddTHH:mm:ss（不含時區）
  static String _localDateTime(DateTime d) =>
      '${_ymd(d)}T${d.hour.toString().padLeft(2, '0')}:'
      '${d.minute.toString().padLeft(2, '0')}:${d.second.toString().padLeft(2, '0')}';

  @override
  Future<StaffAvailability> availability(List<int> serviceIds) async {
    final data = await _client.get('/staff/orders/availability',
        query: {'serviceIds': serviceIds.join(',')});
    return StaffAvailability.fromJson(data as Map<String, dynamic>);
  }

  @override
  Future<CustomerInfo> lookupCustomer({String? plate, String? phone}) async {
    final data = await _client.get('/staff/customers/lookup', query: {
      if (plate != null && plate.isNotEmpty) 'plate': plate,
      if (phone != null && phone.isNotEmpty) 'phone': phone,
    });
    return CustomerInfo.fromJson(data as Map<String, dynamic>);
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
          required int operatorId,
          bool force = false}) =>
      _client.patch('/staff/orders/$orderId', data: {
        'plateNumber': plateNumber,
        'serviceIds': serviceIds,
        'employeeId': employeeId,
        'operatedByEmployeeId': operatorId,
        if (force) 'force': true,
      });

  @override
  Future<void> deleteOrder(int orderId, int operatorId) =>
      _client.delete('/staff/orders/$orderId',
          data: {'operatedByEmployeeId': operatorId});

  @override
  Future<List<OnlineReservation>> todayReservations() =>
      reservationsOn(DateTime.now());

  @override
  Future<List<OnlineReservation>> reservationsOn(DateTime date) async {
    final day = _ymd(date);
    final data = await _client.get('/reservations/by-date-range',
        query: {'startDate': day, 'endDate': day}) as List;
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

  @override
  Future<OnlineReservation> getReservation(int id) async =>
      OnlineReservation.fromJson(
          await _client.get('/reservations/$id') as Map<String, dynamic>);

  /// 後端要等金流退款完成才回應，等待時間比一般請求長。
  @override
  Future<OnlineReservation> cancelReservation(int id, int operatorId) async =>
      OnlineReservation.fromJson(await _client.put('/reservations/$id/cancel',
          data: {'operatedByEmployeeId': operatorId},
          receiveTimeout: const Duration(seconds: 60)) as Map<String, dynamic>);
}
