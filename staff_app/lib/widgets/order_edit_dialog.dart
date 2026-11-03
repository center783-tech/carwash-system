import 'package:flutter/material.dart';

import '../models/employee.dart';
import '../models/order.dart';
import '../models/service_item.dart';

class OrderEditResult {
  final String plateNumber;
  final int serviceId;
  final int? employeeId;
  const OrderEditResult(this.plateNumber, this.serviceId, this.employeeId);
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
  late int? _serviceId = _initialService();
  late int? _employeeId = widget.employees.any((e) => e.id == widget.order.employeeId)
      ? widget.order.employeeId
      : null;
  String? _error;

  int? _initialService() {
    final byId = widget.services.where((s) => s.id == widget.order.serviceId);
    if (byId.isNotEmpty) return byId.first.id;
    final byName =
        widget.services.where((s) => s.name == widget.order.serviceName);
    return byName.isEmpty ? null : byName.first.id;
  }

  @override
  void dispose() {
    _plate.dispose();
    super.dispose();
  }

  void _save() {
    final plate = _plate.text.trim().toUpperCase();
    if (plate.isEmpty) {
      setState(() => _error = '請輸入車牌');
      return;
    }
    if (_serviceId == null) {
      setState(() => _error = '請選擇服務項目');
      return;
    }
    Navigator.pop(context, OrderEditResult(plate, _serviceId!, _employeeId));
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
              TextField(
                key: const Key('edit-plate'),
                controller: _plate,
                textCapitalization: TextCapitalization.characters,
                decoration: const InputDecoration(labelText: '車牌'),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<int>(
                key: const Key('edit-service'),
                initialValue: _serviceId,
                decoration: const InputDecoration(labelText: '服務項目'),
                items: [
                  for (final s in widget.services)
                    DropdownMenuItem(value: s.id, child: Text(s.name)),
                ],
                onChanged: (v) => setState(() => _serviceId = v),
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
