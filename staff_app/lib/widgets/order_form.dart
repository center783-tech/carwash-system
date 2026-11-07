import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../models/employee.dart';
import '../models/order.dart';
import '../models/plate.dart';
import '../models/pricing.dart';
import '../models/service_item.dart';
import '../theme.dart';
import 'service_picker.dart';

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
  PlateType _plateType = PlateType.newStyle;
  Set<int> _serviceIds = {};
  int? _employeeId;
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

  /// 依服務清單順序排列的已選項目。
  List<ServiceItem> get _selected =>
      widget.services.where((s) => _serviceIds.contains(s.id)).toList();

  num get _discountValue => num.tryParse(_discount.text.trim()) ?? 0;

  num get _amount =>
      calcAmount(_selected.fold<num>(0, (sum, s) => sum + s.price), _discountValue);

  Future<void> _submit() async {
    if (_submitting) return;
    final plate = _plate.text.trim().toUpperCase();
    setState(() {
      _plateError = validatePlate(plate, _plateType);
      _serviceError = _selected.isEmpty ? '請至少選擇一項服務' : null;
      _error = null;
    });
    if (_plateError != null || _serviceError != null) return;

    setState(() => _submitting = true);
    final phone = _phone.text.trim();
    final err = await widget.onSubmit(NewOrder(
      plateNumber: plate,
      phone: phone.isEmpty ? null : phone,
      serviceIds: [for (final s in _selected) s.id],
      employeeId: _employeeId,
      discount: _discountValue,
      method: PayMethod.cash,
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
        _serviceIds = {};
        _employeeId = null;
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
    // 車牌與電話固定在上方，選服務往下捲時也看得到。
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 12),
          child: _buildPinnedFields(),
        ),
        const Divider(height: 1),
        Expanded(child: _buildScrollFields(context, text)),
      ],
    );
  }

  Widget _buildPinnedFields() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SegmentedButton<PlateType>(
          key: const Key('plate-type'),
          segments: [
            for (final t in PlateType.values)
              ButtonSegment(value: t, label: Text(t.label)),
          ],
          selected: {_plateType},
          showSelectedIcon: false,
          // 切換新式／舊式時清空已輸入的車牌，避免格式混在一起
          onSelectionChanged: (v) => setState(() {
            _plateType = v.first;
            _plate.clear();
            _plateError = null;
          }),
        ),
        const SizedBox(height: 12),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              flex: 3,
              child: TextField(
                key: const Key('plate-field'),
                controller: _plate,
                textCapitalization: TextCapitalization.characters,
                inputFormatters: [PlateInputFormatter(_plateType)],
                style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w600),
                decoration: InputDecoration(
                  labelText: '車牌（必填）',
                  hintText: _plateType.hint,
                  helperText: '${_plateType.example}，連字號會自動補上',
                  helperMaxLines: 2,
                  errorText: _plateError,
                  errorMaxLines: 2,
                ),
                onChanged: (_) {
                  if (_plateError != null) setState(() => _plateError = null);
                },
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              flex: 2,
              child: TextField(
                key: const Key('phone-field'),
                controller: _phone,
                keyboardType: TextInputType.phone,
                decoration: const InputDecoration(labelText: '電話（選填）'),
              ),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildScrollFields(BuildContext context, TextTheme text) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('服務項目（可複選）', style: text.titleMedium),
        const SizedBox(height: 8),
        ServicePicker(
          services: widget.services,
          selected: _serviceIds,
          onChanged: (v) => setState(() {
            _serviceIds = v;
            _serviceError = null;
          }),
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
        Row(children: [
          const Icon(Icons.payments_outlined, color: AppColors.grey),
          const SizedBox(width: 8),
          Text('收款方式：現金（現場僅收現金）', style: text.titleMedium),
        ]),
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
