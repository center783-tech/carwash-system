import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../models/employee.dart';
import '../models/order.dart';
import '../models/pricing.dart';
import '../models/service_item.dart';
import '../theme.dart';

/// 回傳 null 代表成功，否則為要顯示的錯誤訊息。
typedef SubmitOrder = Future<String?> Function(NewOrder order);

class OrderForm extends StatefulWidget {
  const OrderForm({
    super.key,
    required this.services,
    required this.employees,
    required this.onSubmit,
  });

  final List<ServiceItem> services;
  final List<Employee> employees;
  final SubmitOrder onSubmit;

  @override
  State<OrderForm> createState() => _OrderFormState();
}

class _OrderFormState extends State<OrderForm> {
  final _plate = TextEditingController();
  final _phone = TextEditingController();
  final _discount = TextEditingController();
  int? _serviceId;
  int? _employeeId;
  PayMethod _method = PayMethod.cash;
  bool _submitting = false;
  String? _error;
  String? _plateError;
  String? _serviceError;

  @override
  void initState() {
    super.initState();
    _discount.addListener(() => setState(() {}));
  }

  @override
  void dispose() {
    _plate.dispose();
    _phone.dispose();
    _discount.dispose();
    super.dispose();
  }

  ServiceItem? get _service {
    for (final s in widget.services) {
      if (s.id == _serviceId) return s;
    }
    return null;
  }

  num get _discountValue => num.tryParse(_discount.text.trim()) ?? 0;

  num get _amount => calcAmount(_service?.price ?? 0, _discountValue);

  Future<void> _submit() async {
    if (_submitting) return;
    final plate = _plate.text.trim().toUpperCase();
    setState(() {
      _plateError = plate.isEmpty ? '請輸入車牌' : null;
      _serviceError = _service == null ? '請選擇服務項目' : null;
      _error = null;
    });
    if (_plateError != null || _serviceError != null) return;

    setState(() => _submitting = true);
    final phone = _phone.text.trim();
    final err = await widget.onSubmit(NewOrder(
      plateNumber: plate,
      phone: phone.isEmpty ? null : phone,
      serviceId: _service!.id,
      employeeId: _employeeId,
      discount: _discountValue,
      method: _method,
      amount: _amount,
    ));
    if (!mounted) return;
    setState(() {
      _submitting = false;
      _error = err;
      if (err == null) {
        _plate.clear();
        _phone.clear();
        _discount.clear();
        _serviceId = null;
        _employeeId = null;
        _method = PayMethod.cash;
      }
    });
    if (err == null) {
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(const SnackBar(content: Text('訂單已建立並完成收款')));
    }
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        TextField(
          key: const Key('plate-field'),
          controller: _plate,
          textCapitalization: TextCapitalization.characters,
          decoration:
              InputDecoration(labelText: '車牌（必填）', errorText: _plateError),
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _phone,
          keyboardType: TextInputType.phone,
          decoration: const InputDecoration(labelText: '電話（選填）'),
        ),
        const SizedBox(height: 16),
        Text('服務項目', style: text.titleMedium),
        RadioGroup<int>(
          groupValue: _serviceId,
          onChanged: (v) => setState(() {
            _serviceId = v;
            _serviceError = null;
          }),
          child: Column(
            children: [
              for (final s in widget.services)
                RadioListTile<int>(
                  value: s.id,
                  contentPadding: EdgeInsets.zero,
                  title: Text(s.name),
                  secondary: Text(formatMoney(s.price),
                      style: text.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w600)),
                ),
            ],
          ),
        ),
        if (_serviceError != null)
          Text(_serviceError!,
              style: TextStyle(color: Theme.of(context).colorScheme.error)),
        const SizedBox(height: 12),
        DropdownButtonFormField<int?>(
          key: ValueKey(_employeeId),
          initialValue: _employeeId,
          decoration: const InputDecoration(labelText: '負責員工'),
          items: [
            const DropdownMenuItem<int?>(value: null, child: Text('不指定')),
            for (final e in widget.employees)
              DropdownMenuItem<int?>(value: e.id, child: Text(e.name)),
          ],
          onChanged: (v) => setState(() => _employeeId = v),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const Key('discount-field'),
          controller: _discount,
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          inputFormatters: [
            FilteringTextInputFormatter.allow(RegExp(r'^\d*\.?\d{0,2}'))
          ],
          decoration: const InputDecoration(
              labelText: '手動折扣（選填）', prefixText: 'NT\$ '),
        ),
        const SizedBox(height: 16),
        Text('收款方式', style: text.titleMedium),
        const SizedBox(height: 8),
        SegmentedButton<PayMethod>(
          showSelectedIcon: false,
          segments: [
            for (final m in PayMethod.values)
              ButtonSegment(value: m, label: Text(m.label)),
          ],
          selected: {_method},
          onSelectionChanged: (s) => setState(() => _method = s.first),
        ),
        const SizedBox(height: 16),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: AppColors.ink,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              const Text('應收金額',
                  style: TextStyle(color: Colors.white, fontSize: 18)),
              Text(formatMoney(_amount),
                  key: const Key('amount-text'),
                  style: const TextStyle(
                      color: AppColors.wax,
                      fontSize: 28,
                      fontWeight: FontWeight.w700)),
            ],
          ),
        ),
        if (_error != null) ...[
          const SizedBox(height: 12),
          Text(_error!,
              key: const Key('order-error'),
              style: TextStyle(color: Theme.of(context).colorScheme.error)),
        ],
        const SizedBox(height: 16),
        FilledButton(
          key: const Key('order-submit'),
          onPressed: _submitting ? null : _submit,
          child: _submitting
              ? const SizedBox(
                  width: 24,
                  height: 24,
                  child: CircularProgressIndicator(strokeWidth: 3))
              : const Text('建立訂單並收款'),
        ),
      ],
    );
  }
}
