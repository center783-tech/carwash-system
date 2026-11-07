import 'order.dart';
import 'reservation.dart';

/// 一天的收款統計，收班對帳用。只算已收款的單。
class DailySummary {
  final num walkInCash;
  final int walkInCount;
  final num reservationCash;
  final int reservationCashCount;
  final num onlinePaid;
  final int onlinePaidCount;

  const DailySummary({
    required this.walkInCash,
    required this.walkInCount,
    required this.reservationCash,
    required this.reservationCashCount,
    required this.onlinePaid,
    required this.onlinePaidCount,
  });

  /// 錢箱裡應有的現金：現場訂單 + 線上預約現場收的現金。
  num get cashTotal => walkInCash + reservationCash;

  factory DailySummary.of(
    List<Order> orders,
    List<OnlineReservation> reservations,
  ) {
    num walkInCash = 0, reservationCash = 0, onlinePaid = 0;
    var walkInCount = 0, reservationCashCount = 0, onlinePaidCount = 0;
    for (final o in orders) {
      if (!o.paid || o.status == OrderStatus.cancelled) continue;
      walkInCash += o.amount;
      walkInCount++;
    }
    for (final r in reservations) {
      if (!r.paid || r.status == OrderStatus.cancelled) continue;
      if (r.paymentMethod == 'CASH') {
        reservationCash += r.totalAmount;
        reservationCashCount++;
      } else {
        onlinePaid += r.totalAmount;
        onlinePaidCount++;
      }
    }
    return DailySummary(
      walkInCash: walkInCash,
      walkInCount: walkInCount,
      reservationCash: reservationCash,
      reservationCashCount: reservationCashCount,
      onlinePaid: onlinePaid,
      onlinePaidCount: onlinePaidCount,
    );
  }
}
