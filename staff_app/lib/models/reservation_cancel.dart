import '../api/api_exception.dart';
import 'order.dart';
import 'pricing.dart';
import 'reservation.dart';

/// 店家取消預約的文字與結果，和後台網頁（useStoreCancel.js）一致。
/// 能不能取消、會不會自動退款都以後端為準，這裡只負責說明。

/// 取消後款項怎麼處理；沒收過款回傳空清單。
List<String> refundNotes(OnlineReservation r) => [
  if (r.autoRefundAmount > 0)
    '已線上付款 ${formatMoney(r.autoRefundAmount)}，取消後會自動退款給客人。',
  if (r.manualRefundAmount > 0)
    '已收款 ${formatMoney(r.manualRefundAmount)}，系統不會自動退款，需由店家自行退款給客人。',
  if (r.paid && r.autoRefundAmount <= 0 && r.manualRefundAmount <= 0)
    '這筆已付款，但系統沒有提供退款方式，請先到後台確認款項再取消。',
];

List<String> cancelDialogLines(OnlineReservation r) => [
  if (r.branchName?.isNotEmpty ?? false) '分店：${r.branchName}',
  '客人：${r.memberName}',
  '時段：${r.date} ${r.start}～${r.end}',
  '車牌：${r.plateNumber}',
  '金額：${formatMoney(r.totalAmount)}',
  ...refundNotes(r),
  '取消後會寄信通知客人（客人沒有留 Email 就不會寄），且無法復原。',
];

/// 取消成功的結果。[before] 是確認視窗顯示的資料，[after] 是取消後的資料：
/// 確認期間款項有變動、店員還不知道的，要用需手動關閉的視窗提醒。
CancelOutcome successOutcome(
  OnlineReservation before,
  OnlineReservation after, {
  String message = '已取消預約',
}) {
  final notes = [
    if (after.manualRefundAmount > before.manualRefundAmount)
      '已收款 ${formatMoney(after.manualRefundAmount)}，系統不會自動退款，請由店家退款給客人。',
    if (after.refunded && !before.refunded && before.autoRefundAmount <= 0)
      '客人在確認期間完成線上付款，系統已自動退款。',
    if (after.autoRefundAmount > 0)
      '線上付款 ${formatMoney(after.autoRefundAmount)} 尚未退款，請到金流後台確認。',
  ];
  if (notes.isNotEmpty) return CancelOutcome.dialog('預約已取消，請處理款項', notes);
  final refunded = before.autoRefundAmount > 0 && after.autoRefundAmount <= 0;
  return CancelOutcome.message(refunded ? '$message，並已辦理線上退款' : message);
}

/// 逾時、斷線或閘道錯誤：後端可能還在處理，不能說成「失敗」。
bool _noResult(ApiException e) => e.network || (e.statusCode ?? 0) >= 502;

/// 後端不接受目前的操作人（例如剛離職），在退款之前就擋下。
bool operatorRejected(ApiException e) =>
    e.statusCode == 400 && e.message.contains('操作人不存在或已離職');

String failureTitle(ApiException error) =>
    _noResult(error) ? '尚未確認取消結果' : '取消沒有完成';

/// 取消失敗時給店員看的說明；[fresh] 是失敗後重新讀到的預約，讀不到為 null。
List<String> failureLines(
  ApiException error,
  OnlineReservation before,
  OnlineReservation? fresh,
) {
  if (error.statusCode == 401) return const [sessionExpired];
  final noResult = _noResult(error);
  final completed = fresh?.status == OrderStatus.completed;
  // 分店不符、操作人不符、已完成：後端在退款之前就擋下
  final rejected =
      error.statusCode == 403 || completed || operatorRejected(error);
  return [
    noResult ? '沒有收到伺服器的處理結果。' : error.message,
    if (completed)
      '這筆預約已完成，沒有取消。'
    else if (fresh == null)
      '無法確認這筆預約目前的狀態，請重新整理列表確認，確認前不要再次取消。'
    else if (noResult)
      '系統目前仍顯示未取消，但可能還在處理中，請稍後重新整理確認，確認前不要再次取消。'
    else
      '這筆預約目前沒有取消。',
    if (before.autoRefundAmount > 0 && !rejected)
      '退款可能沒有成功：請先到金流後台確認這筆款項是否已退款，再決定要不要重試，避免漏退或重複退款。',
  ];
}

const sessionExpired = '登入已過期，取消沒有完成。請重新登入後確認這筆預約的狀態。';

/// 取消流程的結果：[message] 用短暫提示；[lines] 不是空的就要用需手動關閉的視窗顯示。
class CancelOutcome {
  const CancelOutcome.message(String this.message)
    : title = '',
      lines = const [];
  const CancelOutcome.dialog(this.title, this.lines) : message = null;

  final String? message;
  final String title;
  final List<String> lines;
}
