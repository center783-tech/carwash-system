import 'order.dart';

/// 線上預約（後端 ReservationResponse）。與現場訂單分開，id 不會互相衝突。
class OnlineReservation {
  final int id;
  final String start;
  final String end;

  /// 預約日期 yyyy-MM-dd。
  final String date;
  final String plateNumber;
  final String memberName;
  final String serviceName;
  final String? employeeName;
  final OrderStatus status;
  final num totalAmount;
  final bool paid;

  /// 已付款時的付款方式代碼（CASH / NEWEBPAY ...），未付款為 null。
  final String? paymentMethod;

  /// 取消時後端會自動線上退款的金額，以及要由店家自行退款的金額（現金等）；沒有為 0。
  final num autoRefundAmount;
  final num manualRefundAmount;

  /// 線上付款是否已退款。
  final bool refunded;
  final String? branchName;

  const OnlineReservation({
    required this.id,
    required this.start,
    required this.end,
    required this.plateNumber,
    required this.memberName,
    required this.serviceName,
    required this.status,
    required this.totalAmount,
    required this.paid,
    this.employeeName,
    this.paymentMethod,
    this.date = '',
    this.autoRefundAmount = 0,
    this.manualRefundAmount = 0,
    this.refunded = false,
    this.branchName,
  });

  factory OnlineReservation.fromJson(Map<String, dynamic> j) {
    String hm(String? t) => t != null && t.length >= 5 ? t.substring(0, 5) : (t ?? '');
    return OnlineReservation(
      id: (j['id'] as num).toInt(),
      start: hm(j['timeSlotStart'] as String?),
      end: hm(j['timeSlotEnd'] as String?),
      plateNumber: j['plateNumber'] as String? ?? '',
      memberName: j['memberName'] as String? ?? '',
      serviceName: j['serviceName'] as String? ?? '',
      employeeName: j['employeeName'] as String?,
      status: OrderStatus.parse(j['status'] as String?),
      totalAmount: j['totalAmount'] as num? ?? 0,
      paid: j['paymentStatus'] == 'PAID',
      paymentMethod: j['paymentMethod'] as String?,
      date: j['reservationDate'] as String? ?? '',
      autoRefundAmount: j['autoRefundAmount'] as num? ?? 0,
      manualRefundAmount: j['manualRefundAmount'] as num? ?? 0,
      refunded: j['paymentStatus'] == 'REFUNDED',
      branchName: j['branchName'] as String?,
    );
  }

  /// 這張預約目前可以做的下一步；null 代表沒有。
  ReservationAction? get nextAction {
    switch (status) {
      case OrderStatus.pending:
        return ReservationAction.confirm;
      case OrderStatus.confirmed:
      case OrderStatus.checkedIn:
      case OrderStatus.inProgress:
        return paid ? ReservationAction.complete : ReservationAction.collectCash;
      case OrderStatus.completed:
      case OrderStatus.cancelled:
        return null;
    }
  }

  /// 已結束（已完成或已取消），列表裡排到最後並淡化。
  bool get finished =>
      status == OrderStatus.completed || status == OrderStatus.cancelled;

  /// 未付款且還在進行中的預約都可以直接現場收現金（後端收款時會一併確認待確認的預約）。
  bool get canCollectCash =>
      !paid && status != OrderStatus.completed && status != OrderStatus.cancelled;

  /// 店家可以取消的狀態（與後端、後台網頁相同）。
  bool get canCancel =>
      status == OrderStatus.pending ||
      status == OrderStatus.confirmed ||
      status == OrderStatus.inProgress;

  String get paymentLabel {
    if (!paid) return '未付款';
    return paymentMethod == 'CASH' ? '已收現金' : '已線上付款';
  }
}

enum ReservationAction {
  confirm('確認預約'),
  collectCash('現場收款'),
  complete('完成');

  final String label;
  const ReservationAction(this.label);
}
