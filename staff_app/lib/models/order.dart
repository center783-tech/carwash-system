enum OrderStatus {
  pending('PENDING', '待確認'),
  confirmed('CONFIRMED', '待報到'),
  checkedIn('CHECKED_IN', '已報到'),
  inProgress('IN_PROGRESS', '施工中'),
  completed('COMPLETED', '已完成'),
  cancelled('CANCELLED', '已取消');

  final String code;
  final String label;
  const OrderStatus(this.code, this.label);

  static OrderStatus parse(String? code) => OrderStatus.values.firstWhere(
        (s) => s.code == code,
        orElse: () => OrderStatus.pending,
      );

  /// 佇列按鈕的下一步；null 代表不能再推進。
  OrderStatus? get next => switch (this) {
        pending || confirmed => checkedIn,
        checkedIn => inProgress,
        inProgress => completed,
        _ => null,
      };

  String? get actionLabel => switch (this) {
        pending || confirmed => '報到',
        checkedIn => '開始施工',
        inProgress => '完成',
        _ => null,
      };
}

class Order {
  final int id;
  final String time;
  final String plateNumber;
  final bool walkIn;
  final String serviceName;
  final String? employeeName;
  final OrderStatus status;

  const Order({
    required this.id,
    required this.time,
    required this.plateNumber,
    required this.walkIn,
    required this.serviceName,
    required this.status,
    this.employeeName,
  });

  Order copyWith({OrderStatus? status}) => Order(
        id: id,
        time: time,
        plateNumber: plateNumber,
        walkIn: walkIn,
        serviceName: serviceName,
        employeeName: employeeName,
        status: status ?? this.status,
      );

  /// 建議契約（後端尚未提供）：
  /// { id, time:"HH:mm[:ss]", plateNumber, source:"ONLINE|WALK_IN", serviceName, employeeName, status }
  factory Order.fromJson(Map<String, dynamic> j) {
    final t = (j['time'] as String? ?? '');
    return Order(
      id: (j['id'] as num).toInt(),
      time: t.length >= 5 ? t.substring(0, 5) : t,
      plateNumber: j['plateNumber'] as String? ?? '',
      walkIn: j['source'] == 'WALK_IN',
      serviceName: j['serviceName'] as String? ?? '',
      employeeName: j['employeeName'] as String?,
      status: OrderStatus.parse(j['status'] as String?),
    );
  }
}

enum PayMethod {
  cash('CASH', '現金'),
  card('CREDIT_CARD', '刷卡');

  final String code;
  final String label;
  const PayMethod(this.code, this.label);
}

class NewOrder {
  final String plateNumber;
  final String? phone;
  final int serviceId;
  final int? employeeId;
  final num discount;
  final PayMethod method;
  final num amount;

  const NewOrder({
    required this.plateNumber,
    required this.serviceId,
    required this.method,
    required this.amount,
    this.phone,
    this.employeeId,
    this.discount = 0,
  });
}
