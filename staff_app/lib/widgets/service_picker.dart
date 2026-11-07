import 'package:flutter/material.dart';

import '../models/pricing.dart';
import '../models/service_item.dart';
import '../theme.dart';

/// 服務項目方框，可複選。點一下選取，再點一下取消。
class ServicePicker extends StatelessWidget {
  const ServicePicker({
    super.key,
    required this.services,
    required this.selected,
    required this.onChanged,
  });

  final List<ServiceItem> services;
  final Set<int> selected;
  final ValueChanged<Set<int>> onChanged;

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(builder: (context, box) {
      const gap = 10.0;
      // 平板右欄約 480 寬，排 3 欄讓服務清單不用往下滑。
      final cols = box.maxWidth >= 440 ? 3 : (box.maxWidth >= 300 ? 2 : 1);
      final width = (box.maxWidth - gap * (cols - 1)) / cols;
      return Wrap(
        spacing: gap,
        runSpacing: gap,
        children: [
          for (final s in services)
            SizedBox(
              width: width,
              child: _Box(
                key: Key('service-${s.id}'),
                service: s,
                on: selected.contains(s.id),
                onTap: () {
                  final next = {...selected};
                  if (!next.add(s.id)) next.remove(s.id);
                  onChanged(next);
                },
              ),
            ),
        ],
      );
    });
  }
}

class _Box extends StatelessWidget {
  const _Box({
    super.key,
    required this.service,
    required this.on,
    required this.onTap,
  });

  final ServiceItem service;
  final bool on;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      checked: on,
      child: Material(
        color: on ? AppColors.rinse.withValues(alpha: 0.12) : Colors.white,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(12),
          side: BorderSide(
              color: on ? AppColors.rinse : AppColors.grey.withValues(alpha: 0.5),
              width: on ? 2 : 1),
        ),
        child: InkWell(
          borderRadius: BorderRadius.circular(12),
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 60),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              // 選取狀態只用邊框與背景表示，不顯示打勾。
              child: Align(
                alignment: Alignment.centerLeft,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(service.name,
                        style: const TextStyle(
                            fontSize: 17, fontWeight: FontWeight.w600)),
                    Text(formatMoney(service.price),
                        style: const TextStyle(
                            fontSize: 16, color: AppColors.grey)),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
