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
  final List<int> serviceIds;
  final String serviceName;
  final int? employeeId;
  final String? employeeName;
  final OrderStatus status;

  /// 應收金額（折扣後）與是否已收款。
  final num amount;
  final bool paid;

  const Order({
    required this.id,
    required this.time,
    required this.plateNumber,
    required this.walkIn,
    required this.serviceName,
    required this.status,
    this.serviceIds = const [],
    this.employeeId,
    this.employeeName,
    this.amount = 0,
    this.paid = false,
  });

  /// 已完成（已收款）的訂單不能再修改或刪除。
  bool get editable =>
      status != OrderStatus.completed && status != OrderStatus.cancelled;

  /// 已結束（已完成或已取消），佇列裡排到最後並淡化。
  bool get finished =>
      status == OrderStatus.completed || status == OrderStatus.cancelled;

  Order copyWith({
    OrderStatus? status,
    String? plateNumber,
    List<int>? serviceIds,
    String? serviceName,
    int? employeeId,
    String? employeeName,
  }) =>
      Order(
        id: id,
        time: time,
        plateNumber: plateNumber ?? this.plateNumber,
        walkIn: walkIn,
        serviceIds: serviceIds ?? this.serviceIds,
        serviceName: serviceName ?? this.serviceName,
        employeeId: employeeId ?? this.employeeId,
        employeeName: employeeName ?? this.employeeName,
        status: status ?? this.status,
        amount: amount,
        paid: paid,
      );

  /// StaffOrderResponse：
  /// { id, time:"HH:mm[:ss]", plateNumber, source, serviceIds, serviceName, employeeId, employeeName, status, amount, paid }
  factory Order.fromJson(Map<String, dynamic> j) {
    final t = (j['time'] as String? ?? '');
    return Order(
      id: (j['id'] as num).toInt(),
      time: t.length >= 5 ? t.substring(0, 5) : t,
      plateNumber: j['plateNumber'] as String? ?? '',
      walkIn: j['source'] == 'WALK_IN',
      serviceIds: [
        for (final v in (j['serviceIds'] as List?) ?? const [])
          (v as num).toInt(),
      ],
      serviceName: j['serviceName'] as String? ?? '',
      employeeId: (j['employeeId'] as num?)?.toInt(),
      employeeName: j['employeeName'] as String?,
      status: OrderStatus.parse(j['status'] as String?),
      amount: j['amount'] as num? ?? 0,
      paid: j['paid'] as bool? ?? false,
    );
  }
}

enum PayMethod {
  // 現場只收現金。
  cash('CASH', '現金');

  final String code;
  final String label;
  const PayMethod(this.code, this.label);
}

class NewOrder {
  final String plateNumber;
  final String? phone;
  final List<int> serviceIds;
  final int? employeeId;
  final num discount;
  final PayMethod method;
  final num amount;

  const NewOrder({
    required this.plateNumber,
    required this.serviceIds,
    required this.method,
    required this.amount,
    this.phone,
    this.employeeId,
    this.discount = 0,
  });
}
