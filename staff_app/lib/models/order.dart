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

  /// 佔用的停車區、預估完成時間 "HH:mm"、對應到的會員名稱（都可能沒有）。
  final String? zoneName;
  final String? estimatedEnd;
  final String? memberName;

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
    this.zoneName,
    this.estimatedEnd,
    this.memberName,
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
        zoneName: zoneName,
        estimatedEnd: estimatedEnd,
        memberName: memberName,
      );

  /// StaffOrderResponse：
  /// { id, time:"HH:mm[:ss]", plateNumber, source, serviceIds, serviceName, employeeId, employeeName, status, amount, paid,
  ///   estimatedEndTime, zoneId, zoneName, memberId, memberName }
  factory Order.fromJson(Map<String, dynamic> j) {
    final t = (j['time'] as String? ?? '');
    final end = j['estimatedEndTime'] as String?;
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
      zoneName: j['zoneName'] as String?,
      estimatedEnd: end != null && end.length >= 5 ? end.substring(0, 5) : end,
      memberName: j['memberName'] as String?,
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

  /// 指定停車區；null 由後端自動挑還有空位的區。
  final int? zoneId;

  /// 現場確認過的會員；null 由後端依車牌／電話自動對應。
  final int? memberId;

  /// 平板產生的單號：同一張單重送（逾時重試、離線補送）後端只會建立一次。
  final String? clientRequestId;

  /// 離線暫存時實際開單的時間；線上直接送出時不帶，用伺服器時間。
  final DateTime? orderedAt;

  /// 已確認「車位已滿／員工正在忙仍要建立」。
  final bool force;

  const NewOrder({
    required this.plateNumber,
    required this.serviceIds,
    required this.method,
    required this.amount,
    this.phone,
    this.employeeId,
    this.discount = 0,
    this.zoneId,
    this.memberId,
    this.clientRequestId,
    this.orderedAt,
    this.force = false,
  });

  NewOrder copyWith({String? clientRequestId, DateTime? orderedAt, bool? force}) =>
      NewOrder(
        plateNumber: plateNumber,
        phone: phone,
        serviceIds: serviceIds,
        employeeId: employeeId,
        discount: discount,
        method: method,
        amount: amount,
        zoneId: zoneId,
        memberId: memberId,
        clientRequestId: clientRequestId ?? this.clientRequestId,
        orderedAt: orderedAt ?? this.orderedAt,
        force: force ?? this.force,
      );

  /// 離線暫存到平板用。
  Map<String, dynamic> toJson() => {
        'plateNumber': plateNumber,
        'phone': phone,
        'serviceIds': serviceIds,
        'employeeId': employeeId,
        'discount': discount,
        'method': method.code,
        'amount': amount,
        'zoneId': zoneId,
        'memberId': memberId,
        'clientRequestId': clientRequestId,
        'orderedAt': orderedAt?.toIso8601String(),
        'force': force,
      };

  factory NewOrder.fromJson(Map<String, dynamic> j) => NewOrder(
        plateNumber: j['plateNumber'] as String? ?? '',
        phone: j['phone'] as String?,
        serviceIds: [
          for (final v in (j['serviceIds'] as List?) ?? const []) (v as num).toInt(),
        ],
        employeeId: (j['employeeId'] as num?)?.toInt(),
        discount: j['discount'] as num? ?? 0,
        method: PayMethod.values.firstWhere((m) => m.code == j['method'],
            orElse: () => PayMethod.cash),
        amount: j['amount'] as num? ?? 0,
        zoneId: (j['zoneId'] as num?)?.toInt(),
        memberId: (j['memberId'] as num?)?.toInt(),
        clientRequestId: j['clientRequestId'] as String?,
        orderedAt: DateTime.tryParse(j['orderedAt'] as String? ?? ''),
        force: j['force'] as bool? ?? false,
      );
}
