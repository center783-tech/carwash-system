import 'package:flutter/material.dart';

import '../models/daily_summary.dart';
import '../models/pricing.dart';
import '../theme.dart';

/// 收款統計列：收班時對錢箱用。
class SummaryBar extends StatelessWidget {
  const SummaryBar({super.key, required this.summary});

  final DailySummary summary;

  @override
  Widget build(BuildContext context) {
    final s = summary;
    return Container(
      color: Colors.white,
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
      child: Wrap(
        spacing: 24,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          _item('現場現金', s.walkInCash, s.walkInCount),
          _item('預約現收', s.reservationCash, s.reservationCashCount),
          _item('線上已付', s.onlinePaid, s.onlinePaidCount),
          Text.rich(
            key: const Key('summary-cash-total'),
            TextSpan(
              children: [
                const TextSpan(
                  text: '現金合計 ',
                  style: TextStyle(color: AppColors.grey),
                ),
                TextSpan(
                  text: formatMoney(s.cashTotal),
                  style: const TextStyle(
                    fontSize: 20,
                    fontWeight: FontWeight.w700,
                    color: AppColors.rinse,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _item(String label, num amount, int count) => Text.rich(
    TextSpan(
      children: [
        TextSpan(
          text: '$label ',
          style: const TextStyle(color: AppColors.grey),
        ),
        TextSpan(
          text: formatMoney(amount),
          style: const TextStyle(fontWeight: FontWeight.w600),
        ),
        TextSpan(
          text: '（$count 筆）',
          style: const TextStyle(color: AppColors.grey),
        ),
      ],
    ),
  );
}
