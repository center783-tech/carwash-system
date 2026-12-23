import 'package:flutter/material.dart';

import '../models/reservation.dart';
import '../models/reservation_cancel.dart';
import 'close_when.dart';

Widget _lines(List<String> lines) => SizedBox(
  width: 480,
  child: SingleChildScrollView(
    child: Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final line in lines)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(line, style: const TextStyle(fontSize: 18)),
          ),
      ],
    ),
  ),
);

/// 取消預約的確認視窗；按「確定取消預約」才回傳 true。
Future<bool> confirmCancelReservation(
  BuildContext context,
  OnlineReservation r, {
  Future<void>? closeWhen,
}) async {
  final ok = await showDialog<bool>(
    context: context,
    builder: (ctx) => CloseWhen(
      signal: closeWhen,
      child: AlertDialog(
        title: const Text('取消預約'),
        content: _lines(cancelDialogLines(r)),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('返回'),
          ),
          FilledButton(
            key: const Key('confirm-cancel-reservation'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('確定取消預約'),
          ),
        ],
      ),
    ),
  );
  return ok == true;
}

/// 取消沒有成功，或款項要處理：要按「我知道了」才會關，不會一閃而過。
Future<void> showCancelResultDialog(
  BuildContext context,
  String title,
  List<String> lines,
) => showDialog<void>(
  context: context,
  barrierDismissible: false,
  builder: (ctx) => PopScope(
    canPop: false,
    child: AlertDialog(
      key: const Key('cancel-result-dialog'),
      icon: Icon(
        Icons.error_outline,
        size: 40,
        color: Theme.of(ctx).colorScheme.error,
      ),
      title: Text(title),
      content: _lines(lines),
      actions: [
        FilledButton(
          onPressed: () => Navigator.pop(ctx),
          child: const Text('我知道了'),
        ),
      ],
    ),
  ),
);
