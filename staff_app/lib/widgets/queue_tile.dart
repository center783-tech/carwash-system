import 'package:flutter/material.dart';

import '../models/order.dart';
import '../theme.dart';

class QueueTile extends StatelessWidget {
  const QueueTile({
    super.key,
    required this.order,
    this.busy = false,
    this.onAction,
    this.onEdit,
    this.onDelete,
    this.onPhotos,
  });

  final Order order;
  final bool busy;

  /// 三個動作都不給時為唯讀（歷史訂單），只顯示狀態。
  final VoidCallback? onAction;
  final VoidCallback? onEdit;
  final VoidCallback? onDelete;

  /// 洗車前照片；不給時不顯示按鈕。
  final VoidCallback? onPhotos;

  @override
  Widget build(BuildContext context) {
    final label = order.status.actionLabel;
    final done = order.status == OrderStatus.completed;
    final text = Theme.of(context).textTheme;

    return Opacity(
      opacity: order.finished ? 0.55 : 1,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            children: [
              SizedBox(
                width: 72,
                child: Text(
                  order.time,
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
                          order.plateNumber,
                          style: text.titleLarge?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        _SourceTag(walkIn: order.walkIn),
                      ],
                    ),
                    const SizedBox(height: 4),
                    Text(
                      [
                        order.serviceName,
                        if (order.employeeName != null) order.employeeName!,
                        if (order.zoneName != null) order.zoneName!,
                        if (order.estimatedEnd != null && !order.finished)
                          '預計 ${order.estimatedEnd} 完成',
                        if (order.memberName != null) '會員 ${order.memberName}',
                      ].join('・'),
                      style: text.bodyMedium?.copyWith(color: AppColors.grey),
                    ),
                  ],
                ),
              ),
              if (onPhotos != null)
                IconButton(
                  key: Key('photos-${order.id}'),
                  tooltip: '洗車前照片',
                  iconSize: 28,
                  constraints: const BoxConstraints(
                    minWidth: 56,
                    minHeight: 56,
                  ),
                  onPressed: onPhotos,
                  icon: const Icon(Icons.photo_camera_outlined),
                ),
              if (order.editable && onEdit != null && onDelete != null) ...[
                IconButton(
                  key: Key('edit-${order.id}'),
                  tooltip: '修改',
                  iconSize: 28,
                  constraints: const BoxConstraints(
                    minWidth: 56,
                    minHeight: 56,
                  ),
                  onPressed: busy ? null : onEdit,
                  icon: const Icon(Icons.edit_outlined),
                ),
                IconButton(
                  key: Key('delete-${order.id}'),
                  tooltip: '刪除',
                  iconSize: 28,
                  constraints: const BoxConstraints(
                    minWidth: 56,
                    minHeight: 56,
                  ),
                  color: Theme.of(context).colorScheme.error,
                  onPressed: busy ? null : onDelete,
                  icon: const Icon(Icons.delete_outline),
                ),
              ],
              const SizedBox(width: 8),
              SizedBox(
                width: 128,
                child: done || label == null || onAction == null
                    ? Center(
                        child: Text(
                          order.status.label,
                          style: text.titleMedium?.copyWith(
                            color: AppColors.grey,
                          ),
                        ),
                      )
                    : FilledButton(
                        onPressed: busy ? null : onAction,
                        style: order.status == OrderStatus.inProgress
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
                            : Text(label),
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _SourceTag extends StatelessWidget {
  const _SourceTag({required this.walkIn});
  final bool walkIn;

  @override
  Widget build(BuildContext context) {
    final color = walkIn ? AppColors.wax : AppColors.rinse;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 2),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: color),
      ),
      child: Text(
        walkIn ? '現場' : '線上',
        style: const TextStyle(
          fontSize: 16,
          fontWeight: FontWeight.w600,
          color: AppColors.ink,
        ),
      ),
    );
  }
}
