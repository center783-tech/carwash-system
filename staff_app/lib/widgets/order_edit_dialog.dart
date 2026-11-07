import 'package:flutter/material.dart';

import '../models/employee.dart';
import '../models/order.dart';
import '../models/plate.dart';
import '../models/service_item.dart';
import 'service_picker.dart';

class OrderEditResult {
  final String plateNumber;
  final List<int> serviceIds;
  final int? employeeId;
  const OrderEditResult(this.plateNumber, this.serviceIds, this.employeeId);
}

/// 修改車牌、服務項目、負責員工；取消回傳 null。
Future<OrderEditResult?> showOrderEditDialog(
  BuildContext context, {
  required Order order,
  required List<ServiceItem> services,
  required List<Employee> employees,
}) {
  return showDialog<OrderEditResult>(
    context: context,
    builder: (_) =>
        _EditDialog(order: order, services: services, employees: employees),
  );
}

class _EditDialog extends StatefulWidget {
  const _EditDialog(
      {required this.order, required this.services, required this.employees});
  final Order order;
  final List<ServiceItem> services;
  final List<Employee> employees;

  @override
  State<_EditDialog> createState() => _EditDialogState();
}

class _EditDialogState extends State<_EditDialog> {
  late final TextEditingController _plate =
      TextEditingController(text: widget.order.plateNumber);
  late PlateType _plateType = PlateType.of(widget.order.plateNumber);
  late Set<int> _serviceIds = _initialServices();
  late int? _employeeId = widget.employees.any((e) => e.id == widget.order.employeeId)
      ? widget.order.employeeId
      : null;
  String? _error;

  Set<int> _initialServices() {
    final known = {for (final s in widget.services) s.id};
    final byId = widget.order.serviceIds.where(known.contains).toSet();
    if (byId.isNotEmpty) return byId;
    // 沒有 id 時用名稱比對（名稱以「、」串接）。
    final names = widget.order.serviceName.split('、');
    return {
      for (final s in widget.services)
        if (names.contains(s.name)) s.id
    };
  }

  @override
  void dispose() {
    _plate.dispose();
    super.dispose();
  }

  void _save() {
    final plate = _plate.text.trim().toUpperCase();
    // 車牌沒改就不檢查格式，避免舊資料格式不符時連服務都改不了。
    final plateError = plate == widget.order.plateNumber
        ? null
        : validatePlate(plate, _plateType);
    if (plateError != null) {
      setState(() => _error = plateError);
      return;
    }
    if (_serviceIds.isEmpty) {
      setState(() => _error = '請至少選擇一項服務');
      return;
    }
    final ids = [
      for (final s in widget.services)
        if (_serviceIds.contains(s.id)) s.id
    ];
    Navigator.pop(context, OrderEditResult(plate, ids, _employeeId));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('修改訂單'),
      content: SizedBox(
        width: 420,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SizedBox(
                width: double.infinity,
                child: SegmentedButton<PlateType>(
                  segments: [
                    for (final t in PlateType.values)
                      ButtonSegment(value: t, label: Text(t.label)),
                  ],
                  selected: {_plateType},
                  showSelectedIcon: false,
                  onSelectionChanged: (v) => setState(() {
                    _plateType = v.first;
                    _plate.clear();
                  }),
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                key: const Key('edit-plate'),
                controller: _plate,
                textCapitalization: TextCapitalization.characters,
                inputFormatters: [PlateInputFormatter(_plateType)],
                decoration: InputDecoration(
                    labelText: '車牌', hintText: _plateType.hint),
              ),
              const SizedBox(height: 12),
              Align(
                alignment: Alignment.centerLeft,
                child: Text('服務項目（可複選）',
                    style: Theme.of(context).textTheme.titleMedium),
              ),
              const SizedBox(height: 8),
              ServicePicker(
                services: widget.services,
                selected: _serviceIds,
                onChanged: (v) => setState(() {
                  _serviceIds = v;
                  _error = null;
                }),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<int?>(
                initialValue: _employeeId,
                decoration: const InputDecoration(labelText: '負責員工'),
                items: [
                  const DropdownMenuItem<int?>(value: null, child: Text('不指定')),
                  for (final e in widget.employees)
                    DropdownMenuItem<int?>(value: e.id, child: Text(e.name)),
                ],
                onChanged: (v) => setState(() => _employeeId = v),
              ),
              if (_error != null) ...[
                const SizedBox(height: 12),
                Text(_error!,
                    style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context), child: const Text('取消')),
        FilledButton(
            key: const Key('edit-save'),
            onPressed: _save,
            child: const Text('儲存')),
      ],
    );
  }
}
