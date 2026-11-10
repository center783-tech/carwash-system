import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';

import '../models/availability.dart';
import '../models/customer.dart';
import '../models/employee.dart';
import '../models/order.dart';
import '../models/plate.dart';
import '../models/pricing.dart';
import '../models/service_item.dart';
import '../theme.dart';
import 'service_picker.dart';

/// 回傳 null 代表成功，否則為要顯示的錯誤訊息。
typedef SubmitOrder = Future<String?> Function(NewOrder order);

/// 開單前查詢停車區剩餘車位與忙碌中的員工；查不到回傳 null。
typedef LoadAvailability = Future<StaffAvailability?> Function(List<int> serviceIds);

/// 用車牌／電話查客人；查不到回傳 null。
typedef LookupCustomer = Future<CustomerInfo?> Function(String? plate, String? phone);

class OrderForm extends StatefulWidget {
  const OrderForm({
    super.key,
    required this.services,
    required this.employees,
    required this.onSubmit,
    this.loadAvailability,
    this.lookupCustomer,
    this.successText,
  });

  final List<ServiceItem> services;
  final List<Employee> employees;
  final SubmitOrder onSubmit;
  final LoadAvailability? loadAvailability;
  final LookupCustomer? lookupCustomer;

  /// 送出成功後的提示文字（例如離線暫存時改成另一段說明）。
  final String Function()? successText;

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

  /// 停車區：null 代表讓系統自動挑還有空位的區。
  int? _zoneId;
  StaffAvailability? _availability;
  int _availabilitySeq = 0;

  CustomerInfo? _customer;
  Timer? _lookupDebounce;
  int _lookupSeq = 0;

  @override
  void initState() {
    super.initState();
    _discount.addListener(() => setState(() {}));
    _loadAvailability();
  }

  @override
  void dispose() {
    _lookupDebounce?.cancel();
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

  /// 依目前選的服務查各停車區剩幾個車位（回應較慢時只採用最後一次查詢）。
  Future<void> _loadAvailability() async {
    final load = widget.loadAvailability;
    if (load == null) return;
    final seq = ++_availabilitySeq;
    final result = await load([for (final s in _selected) s.id]);
    if (!mounted || seq != _availabilitySeq) return;
    setState(() {
      _availability = result;
      // 原本選的區被停用了就改回自動
      if (_zoneId != null && !(result?.zones.any((z) => z.id == _zoneId) ?? false)) {
        _zoneId = null;
      }
    });
  }

  /// 車牌輸入完整或電話打完後，查是不是會員、來過幾次。
  void _scheduleLookup() {
    final lookup = widget.lookupCustomer;
    if (lookup == null) return;
    _lookupDebounce?.cancel();
    final plate = _plate.text.trim().toUpperCase();
    final phone = _phone.text.trim();
    final plateOk = validatePlate(plate, _plateType) == null;
    final phoneOk = phone.length >= 8;
    if (!plateOk && !phoneOk) {
      _lookupSeq++;
      if (_customer != null) setState(() => _customer = null);
      return;
    }
    _lookupDebounce = Timer(const Duration(milliseconds: 500), () async {
      final seq = ++_lookupSeq;
      final info = await lookup(plateOk ? plate : null, phoneOk ? phone : null);
      if (!mounted || seq != _lookupSeq) return;
      setState(() => _customer = info);
    });
  }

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
      zoneId: _zoneId,
      memberId: _customer?.memberId,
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
        _zoneId = null;
        _customer = null;
        _lookupDebounce?.cancel();
        _lookupSeq++;
      }
    });
    if (err == null) {
      _loadAvailability();
      final msg = widget.successText?.call() ?? '訂單已建立並完成收款';
      ScaffoldMessenger.of(context)
        ..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(msg)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    // 平板一個畫面放得下整張單，不用往下滑：
    // 車牌與電話固定在上方、應收金額與結帳按鈕固定在下方，
    // 中間服務項目太多時才會捲動（上下兩區仍然看得到）。
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 10),
          child: _buildPinnedFields(text),
        ),
        const Divider(height: 1),
        Expanded(child: _buildMiddleFields(context, text)),
        const Divider(height: 1),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
          child: _buildCheckout(context),
        ),
      ],
    );
  }

  Widget _buildPinnedFields(TextTheme text) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Text('新增現場訂單',
                style: text.titleLarge?.copyWith(fontWeight: FontWeight.w700)),
            const SizedBox(width: 12),
            Expanded(
              child: SegmentedButton<PlateType>(
                key: const Key('plate-type'),
                segments: [
                  for (final t in PlateType.values)
                    ButtonSegment(value: t, label: Text(t.label)),
                ],
                selected: {_plateType},
                showSelectedIcon: false,
                // 切換新式／舊式時清空已輸入的車牌，避免格式混在一起
                onSelectionChanged: (v) {
                  setState(() {
                    _plateType = v.first;
                    _plate.clear();
                    _plateError = null;
                  });
                  _scheduleLookup();
                },
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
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
                // 格式說明放在提示文字（連字號會自動補上），不另外佔一行
                decoration: InputDecoration(
                  labelText: '車牌（必填）',
                  hintText: _plateType.hint,
                  errorText: _plateError,
                  errorMaxLines: 2,
                ),
                onChanged: (_) {
                  if (_plateError != null) setState(() => _plateError = null);
                  _scheduleLookup();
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
                onChanged: (_) => _scheduleLookup(),
              ),
            ),
          ],
        ),
        if (_customer != null)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: _CustomerCard(
              info: _customer!,
              onFillPhone: _phone.text.trim().isEmpty && _customer!.memberPhone != null
                  ? () => setState(() => _phone.text = _customer!.memberPhone!)
                  : null,
            ),
          ),
      ],
    );
  }

  Widget _buildMiddleFields(BuildContext context, TextTheme text) {
    return ListView(
      key: const Key('order-form-scroll'),
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
      children: [
        Text('服務項目（可複選）', style: text.titleMedium),
        const SizedBox(height: 8),
        ServicePicker(
          services: widget.services,
          selected: _serviceIds,
          onChanged: (v) {
            setState(() {
              _serviceIds = v;
              _serviceError = null;
            });
            _loadAvailability();
          },
        ),
        if (_serviceError != null)
          Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Text(_serviceError!,
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        ..._buildZonePicker(context, text),
        const SizedBox(height: 12),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: DropdownButtonFormField<int?>(
                key: ValueKey(_employeeId),
                initialValue: _employeeId,
                isExpanded: true,
                decoration: const InputDecoration(labelText: '負責員工'),
                items: [
                  const DropdownMenuItem<int?>(value: null, child: Text('不指定')),
                  for (final e in widget.employees)
                    DropdownMenuItem<int?>(
                      value: e.id,
                      child: Text(
                        _isBusy(e.id) ? '${e.name}（忙碌中）' : e.name,
                        style: _isBusy(e.id)
                            ? const TextStyle(color: AppColors.grey)
                            : null,
                      ),
                    ),
                ],
                onChanged: (v) => setState(() => _employeeId = v),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                key: const Key('discount-field'),
                controller: _discount,
                keyboardType:
                    const TextInputType.numberWithOptions(decimal: true),
                inputFormatters: [
                  FilteringTextInputFormatter.allow(RegExp(r'^\d*\.?\d{0,2}'))
                ],
                decoration: const InputDecoration(
                    labelText: '手動折扣（選填）', prefixText: 'NT\$ '),
              ),
            ),
          ],
        ),
      ],
    );
  }

  bool _isBusy(int employeeId) =>
      _availability?.busyEmployeeIds.contains(employeeId) ?? false;

  /// 停車區：線上預約和現場單共用車位，這裡顯示從現在做到預估完成時間還剩幾個位子。
  List<Widget> _buildZonePicker(BuildContext context, TextTheme text) {
    final a = _availability;
    if (a == null || a.zones.isEmpty) return const [];
    final error = Theme.of(context).colorScheme.error;
    Widget chip(Key key, String label, bool selected, VoidCallback onTap,
            {bool full = false}) =>
        ChoiceChip(
          key: key,
          label: Text(label,
              style: TextStyle(fontSize: 16, color: full ? error : null)),
          selected: selected,
          showCheckmark: false,
          selectedColor: AppColors.rinse.withValues(alpha: 0.12),
          side: BorderSide(
              color: selected ? AppColors.rinse : AppColors.grey.withValues(alpha: 0.5),
              width: selected ? 2 : 1),
          onSelected: (_) => onTap(),
        );
    return [
      const SizedBox(height: 12),
      Text(
          _selected.isEmpty ? '停車區' : '停車區（預估 ${a.end} 完成）',
          style: text.titleMedium),
      const SizedBox(height: 8),
      Wrap(
        spacing: 8,
        runSpacing: 8,
        children: [
          chip(const Key('zone-auto'), '自動', _zoneId == null,
              () => setState(() => _zoneId = null)),
          for (final z in a.zones)
            chip(Key('zone-${z.id}'),
                '${z.name}・${z.full ? '已滿' : '剩 ${z.available}'}',
                _zoneId == z.id, () => setState(() => _zoneId = z.id),
                full: z.full),
        ],
      ),
      if (a.allFull)
        Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Text('所有停車區都已滿（含線上預約），送出時會再跟你確認',
              key: const Key('zones-full'), style: TextStyle(color: error)),
        ),
    ];
  }

  /// 應收金額與結帳按鈕並排；現場只收現金，直接標在金額上。
  Widget _buildCheckout(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (_error != null)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(_error!,
                key: const Key('order-error'),
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        Row(
          children: [
            Expanded(
              child: Container(
                height: 64,
                padding: const EdgeInsets.symmetric(horizontal: 16),
                decoration: BoxDecoration(
                  color: AppColors.ink,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Row(
                  children: [
                    const Text('應收（現金）',
                        style: TextStyle(color: Colors.white, fontSize: 16)),
                    const SizedBox(width: 8),
                    // 金額位數多時縮小字體，不要超出框
                    Expanded(
                      child: FittedBox(
                        fit: BoxFit.scaleDown,
                        alignment: Alignment.centerRight,
                        child: Text(formatMoney(_amount),
                            key: const Key('amount-text'),
                            style: const TextStyle(
                                color: AppColors.wax,
                                fontSize: 26,
                                fontWeight: FontWeight.w700)),
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 12),
            SizedBox(
              height: 64,
              child: FilledButton(
                key: const Key('order-submit'),
                onPressed: _submitting ? null : _submit,
                child: _submitting
                    ? const SizedBox(
                        width: 24,
                        height: 24,
                        child: CircularProgressIndicator(strokeWidth: 3))
                    : const Text('建立訂單並收款'),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

/// 車牌／電話對到的客人：會員資料、來店次數、上次做的服務。
class _CustomerCard extends StatelessWidget {
  const _CustomerCard({required this.info, this.onFillPhone});

  final CustomerInfo info;
  final VoidCallback? onFillPhone;

  @override
  Widget build(BuildContext context) {
    final last = info.lastVisitDate;
    final parts = <String>[
      if (info.isMember) '會員 ${info.memberName ?? ''}' else '非會員',
      if (info.isMember && info.lineBound) '已綁 LINE',
      if (info.availableCouponCount > 0) '${info.availableCouponCount} 張優惠券可用',
      '第 ${info.visitCount + 1} 次來店',
      if (last != null)
        '上次 ${DateFormat('MM/dd').format(last)}'
            '${info.lastServiceName != null ? ' ${info.lastServiceName}' : ''}',
    ];
    return Container(
      key: const Key('customer-card'),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(
        color: AppColors.rinse.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: AppColors.rinse.withValues(alpha: 0.4)),
      ),
      child: Row(
        children: [
          Icon(info.isMember ? Icons.verified_user_outlined : Icons.person_outline,
              color: AppColors.rinse),
          const SizedBox(width: 8),
          Expanded(
            child: Text(parts.join('・'),
                style: const TextStyle(fontSize: 15), maxLines: 2,
                overflow: TextOverflow.ellipsis),
          ),
          if (onFillPhone != null)
            TextButton(
              key: const Key('fill-member-phone'),
              onPressed: onFillPhone,
              child: const Text('帶入電話'),
            ),
        ],
      ),
    );
  }
}
