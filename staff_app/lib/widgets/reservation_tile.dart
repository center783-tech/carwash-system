import 'package:flutter/material.dart';

import '../models/pricing.dart';
import '../models/reservation.dart';
import '../theme.dart';

class ReservationTile extends StatelessWidget {
  const ReservationTile({
    super.key,
    required this.reservation,
    this.busy = false,
    this.onAction,
    this.onCollectCash,
    this.onPhotos,
  });

  final OnlineReservation reservation;
  final bool busy;

  /// 不給時為唯讀（歷史訂單），只顯示狀態。
  final VoidCallback? onAction;

  /// 直接現場收款（待確認的預約也能收）。
  final VoidCallback? onCollectCash;

  /// 洗車前照片；不給時不顯示按鈕。
  final VoidCallback? onPhotos;

  @override
  Widget build(BuildContext context) {
    final r = reservation;
    final action = r.nextAction;
    final text = Theme.of(context).textTheme;

    return Opacity(
      opacity: r.finished ? 0.55 : 1,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            children: [
              SizedBox(
                width: 72,
                child: Text(
                  r.start,
                  style: text.titleLarge?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Wrap(
                      spacing: 8,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Text(
                          r.plateNumber,
                          style: text.titleLarge?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        _Chip(label: r.status.label, color: AppColors.rinse),
                        _Chip(
                          label: r.paymentLabel,
                          color: r.paid ? AppColors.rinse : AppColors.wax,
                        ),
                      ],
                    ),
                    const SizedBox(height: 4),
                    Text(
                      [
                        r.serviceName,
                        formatMoney(r.totalAmount),
                        if (r.memberName.isNotEmpty) r.memberName,
                        if (r.employeeName != null) r.employeeName!,
                      ].join('・'),
                      style: text.bodyMedium?.copyWith(color: AppColors.grey),
                    ),
                  ],
                ),
              ),
              if (onPhotos != null)
                IconButton(
                  key: Key('reservation-photos-${r.id}'),
                  tooltip: '洗車前照片',
                  iconSize: 28,
                  constraints: const BoxConstraints(
                    minWidth: 56,
                    minHeight: 56,
                  ),
                  onPressed: onPhotos,
                  icon: const Icon(Icons.photo_camera_outlined),
                ),
              const SizedBox(width: 12),
              // 待確認的預約主按鈕是「確認預約」，另外提供直接現場收款。
              if (r.canCollectCash &&
                  action != ReservationAction.collectCash &&
                  onCollectCash != null) ...[
                SizedBox(
                  width: 128,
                  child: OutlinedButton(
                    key: Key('reservation-collect-${r.id}'),
                    onPressed: busy ? null : onCollectCash,
                    child: const Text('現場收款'),
                  ),
                ),
                const SizedBox(width: 8),
              ],
              SizedBox(
                width: 128,
                child: action == null || onAction == null
                    ? Center(
                        child: Text(
                          r.status.label,
                          style: text.titleMedium?.copyWith(
                            color: AppColors.grey,
                          ),
                        ),
                      )
                    : FilledButton(
                        key: Key('reservation-action-${r.id}'),
                        onPressed: busy ? null : onAction,
                        style: action == ReservationAction.collectCash
                            ? FilledButton.styleFrom(
                                backgroundColor: AppColors.wax,
                                foregroundColor: AppColors.ink,
                              )
                            : null,
                        child: busy
                            ? const SizedBox(
                                width: 22,
                                height: 22,
                                child: CircularProgressIndicator(
                                  strokeWidth: 3,
                                ),
                              )
                            : Text(action.label),
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Chip extends StatelessWidget {
  const _Chip({required this.label, required this.color});
  final String label;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 2),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: color),
      ),
      child: Text(
        label,
        style: const TextStyle(
          fontSize: 16,
          fontWeight: FontWeight.w600,
          color: AppColors.ink,
        ),
      ),
    );
  }
}
