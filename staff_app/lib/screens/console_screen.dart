import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../api/staff_api.dart';
import '../config.dart';
import '../models/order.dart';
import '../models/pricing.dart';
import '../models/reservation.dart';
import '../providers/auth_provider.dart';
import '../providers/console_provider.dart';
import '../theme.dart';
import '../widgets/order_edit_dialog.dart';
import '../widgets/order_form.dart';
import '../widgets/pin_dialog.dart';
import '../widgets/queue_tile.dart';
import '../widgets/reservation_tile.dart';
import '../widgets/summary_bar.dart';
import '../widgets/tile_list.dart';
import 'history_screen.dart';

class ConsoleScreen extends StatelessWidget {
  const ConsoleScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            const _TopBar(),
            Expanded(
              child: c.initialLoading
                  ? const Center(child: CircularProgressIndicator())
                  : const Row(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Expanded(flex: 3, child: _QueuePane()),
                        VerticalDivider(width: 1),
                        Expanded(flex: 2, child: _FormPane()),
                      ],
                    ),
            ),
          ],
        ),
      ),
    );
  }
}

class _TopBar extends StatelessWidget {
  const _TopBar();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    return Container(
      color: AppColors.ink,
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      child: Row(
        children: [
          const Text(
            '現場操作台',
            style: TextStyle(
              color: Colors.white,
              fontSize: 22,
              fontWeight: FontWeight.w700,
            ),
          ),
          // 開著模擬資料時一定要看得出來，避免誤以為有連到系統。
          if (AppConfig.useMockStaff) ...[
            const SizedBox(width: 12),
            Container(
              key: const Key('mock-banner'),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                color: const Color(0xFFB3261E),
                borderRadius: BorderRadius.circular(8),
              ),
              child: const Text(
                '示範資料・未連線系統',
                style: TextStyle(
                  color: Colors.white,
                  fontSize: 16,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ],
          const SizedBox(width: 16),
          Container(
            width: 220,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            decoration: BoxDecoration(
              color: Colors.white,
              borderRadius: BorderRadius.circular(12),
            ),
            child: DropdownButtonHideUnderline(
              child: DropdownButton<int>(
                key: const Key('operator-dropdown'),
                value: c.operatorId,
                isExpanded: true,
                hint: const Text('選擇操作人'),
                itemHeight: 56,
                items: [
                  for (final e in c.employees)
                    DropdownMenuItem(
                      value: e.id,
                      child: Row(
                        children: [
                          Expanded(child: Text(e.name)),
                          if (e.hasPin)
                            const Icon(
                              Icons.lock_outline,
                              size: 18,
                              color: AppColors.grey,
                            ),
                        ],
                      ),
                    ),
                ],
                onChanged: (v) => _selectOperator(context, c, v),
              ),
            ),
          ),
          const Spacer(),
          const _SyncStatus(),
          const SizedBox(width: 16),
          const _Clock(),
          const SizedBox(width: 16),
          const Icon(Icons.account_circle, color: Colors.white),
          const SizedBox(width: 6),
          Text(
            context.watch<AuthProvider>().username ?? '',
            key: const Key('current-user'),
            style: const TextStyle(color: Colors.white, fontSize: 18),
          ),
          const SizedBox(width: 8),
          OutlinedButton.icon(
            key: const Key('history-button'),
            style: OutlinedButton.styleFrom(
              foregroundColor: Colors.white,
              side: const BorderSide(color: Colors.white70),
            ),
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute(
                builder: (_) => HistoryScreen(api: context.read<StaffApi>()),
              ),
            ),
            icon: const Icon(Icons.history),
            label: const Text('歷史訂單'),
          ),
          const SizedBox(width: 8),
          OutlinedButton.icon(
            key: const Key('logout-button'),
            style: OutlinedButton.styleFrom(
              foregroundColor: Colors.white,
              side: const BorderSide(color: Colors.white70),
            ),
            onPressed: () => _confirmLogout(context),
            icon: const Icon(Icons.logout),
            label: const Text('登出'),
          ),
        ],
      ),
    );
  }
}

/// 有設定 PIN 的員工要先驗證才能切換為操作人。
Future<void> _selectOperator(
  BuildContext context,
  ConsoleProvider c,
  int? id,
) async {
  if (id == null || id == c.operatorId) return;
  final messenger = ScaffoldMessenger.of(context);
  final emp = c.employees.firstWhere((e) => e.id == id);
  if (emp.hasPin) {
    final pin = await showPinDialog(context, emp.name);
    if (pin == null) return;
    final err = await c.verifyPin(id, pin);
    if (err != null) {
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(err)));
      return;
    }
  }
  await c.setOperator(id);
}

/// 最後更新時間；連線有問題時變紅色。點一下立即重新整理。
class _SyncStatus extends StatelessWidget {
  const _SyncStatus();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    final t = c.lastUpdated;
    final time = t == null ? '--:--' : DateFormat('HH:mm:ss').format(t);
    final error = c.hasError;
    return Tooltip(
      message: error ? '連線異常，畫面可能不是最新資料，點一下重試' : '點一下立即重新整理',
      child: InkWell(
        key: const Key('sync-status'),
        borderRadius: BorderRadius.circular(8),
        onTap: c.refresh,
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          decoration: error
              ? BoxDecoration(
                  color: const Color(0xFFB3261E),
                  borderRadius: BorderRadius.circular(8),
                )
              : null,
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                error ? Icons.cloud_off : Icons.cloud_done,
                color: Colors.white,
                size: 20,
              ),
              const SizedBox(width: 6),
              Text(
                error ? '連線異常・$time' : time,
                style: const TextStyle(color: Colors.white, fontSize: 16),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Future<void> _confirmLogout(BuildContext context) async {
  final auth = context.read<AuthProvider>();
  final ok = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: const Text('登出'),
      content: const Text('確定要登出嗎？'),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(ctx, false),
          child: const Text('取消'),
        ),
        FilledButton(
          key: const Key('confirm-logout'),
          onPressed: () => Navigator.pop(ctx, true),
          child: const Text('登出'),
        ),
      ],
    ),
  );
  if (ok == true) await auth.logout();
}

class _Clock extends StatefulWidget {
  const _Clock();

  @override
  State<_Clock> createState() => _ClockState();
}

class _ClockState extends State<_Clock> {
  DateTime _now = DateTime.now();
  late final Timer _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(
      const Duration(seconds: 1),
      (_) => setState(() => _now = DateTime.now()),
    );
  }

  @override
  void dispose() {
    _timer.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
    // 上方列空間有限，不顯示年份
    final date = DateFormat('MM/dd').format(_now);
    final time = DateFormat('HH:mm:ss').format(_now);
    return Text(
      '$date（週${weekdays[_now.weekday - 1]}） $time',
      style: const TextStyle(color: Colors.white, fontSize: 16),
    );
  }
}

/// 左欄：收款統計、搜尋，以及 現場佇列／線上預約／全部 三個分頁。
class _QueuePane extends StatefulWidget {
  const _QueuePane();

  @override
  State<_QueuePane> createState() => _QueuePaneState();
}

class _QueuePaneState extends State<_QueuePane>
    with SingleTickerProviderStateMixin {
  late final TabController _tabs = TabController(length: 3, vsync: this);

  @override
  void initState() {
    super.initState();
    // 「線上預約」與「全部」分頁都看得到線上預約，切過去就清掉紅點。
    _tabs.addListener(
      () => context.read<ConsoleProvider>().setReservationTabActive(
        _tabs.index != 0,
      ),
    );
  }

  @override
  void dispose() {
    _tabs.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SummaryBar(summary: c.summary),
        const Divider(height: 1),
        TabBar(
          controller: _tabs,
          labelStyle: const TextStyle(
            fontSize: 18,
            fontWeight: FontWeight.w700,
          ),
          unselectedLabelStyle: const TextStyle(fontSize: 18),
          tabs: [
            Tab(height: 56, text: '現場佇列（${c.visibleOrders.length}）'),
            Tab(
              height: 56,
              child: Badge(
                key: const Key('reservation-badge'),
                isLabelVisible: c.unseenReservations > 0,
                label: Text('${c.unseenReservations}'),
                offset: const Offset(14, -6),
                child: Text('線上預約（${c.visibleReservations.length}）'),
              ),
            ),
            Tab(height: 56, text: '全部（${c.timeline.length}）'),
          ],
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
          child: Row(
            children: [
              PlateSearchField(onChanged: c.setPlateQuery),
              const Spacer(),
              FilterChip(
                key: const Key('hide-finished'),
                label: const Text('隱藏已完成', style: TextStyle(fontSize: 16)),
                selected: c.hideFinished,
                onSelected: c.setHideFinished,
              ),
            ],
          ),
        ),
        Expanded(
          child: TabBarView(
            controller: _tabs,
            // 禁止左右滑動切換，避免誤觸佇列按鈕時跳頁。
            physics: const NeverScrollableScrollPhysics(),
            children: [
              TileList(
                error: c.queueError,
                emptyText: _emptyText(c, '今日尚無訂單'),
                onRefresh: c.refresh,
                itemCount: c.visibleOrders.length,
                itemBuilder: (context, i) =>
                    _orderTile(context, c, c.visibleOrders[i]),
              ),
              TileList(
                error: c.reservationError,
                emptyText: _emptyText(c, '今日沒有線上預約'),
                onRefresh: c.refresh,
                itemCount: c.visibleReservations.length,
                itemBuilder: (context, i) =>
                    _reservationTile(context, c, c.visibleReservations[i]),
              ),
              TileList(
                error: c.queueError ?? c.reservationError,
                emptyText: _emptyText(c, '今日尚無訂單'),
                onRefresh: c.refresh,
                itemCount: c.timeline.length,
                itemBuilder: (context, i) {
                  final x = c.timeline[i];
                  return x is Order
                      ? _orderTile(context, c, x)
                      : _reservationTile(context, c, x as OnlineReservation);
                },
              ),
            ],
          ),
        ),
      ],
    );
  }
}

String _emptyText(ConsoleProvider c, String empty) {
  if (c.plateQuery.trim().isNotEmpty) return '找不到符合的車牌';
  if (c.hideFinished) return '目前沒有進行中的單';
  return empty;
}

void _toast(ScaffoldMessengerState messenger, String? msg) {
  if (msg == null) return;
  messenger
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(msg)));
}

Widget _reservationTile(
  BuildContext context,
  ConsoleProvider c,
  OnlineReservation r,
) {
  final messenger = ScaffoldMessenger.of(context);
  return ReservationTile(
    reservation: r,
    busy: c.busyReservationIds.contains(r.id),
    onAction: () async {
      // 收款動作一律先確認金額，避免誤按。
      if (r.nextAction == ReservationAction.collectCash &&
          !await _confirmCash(context, r)) {
        return;
      }
      final err = await c.runReservationAction(r);
      _toast(messenger, err);
    },
    onCollectCash: () async {
      if (!await _confirmCash(context, r)) return;
      final err = await c.runReservationAction(
        r,
        action: ReservationAction.collectCash,
      );
      _toast(messenger, err ?? '已收款 ${r.plateNumber}');
    },
  );
}

Widget _orderTile(BuildContext context, ConsoleProvider c, Order o) {
  final messenger = ScaffoldMessenger.of(context);
  return QueueTile(
    order: o,
    busy: c.busyOrderIds.contains(o.id),
    onAction: () async {
      final err = await c.advance(o);
      _toast(messenger, err);
    },
    onEdit: () async {
      final r = await showOrderEditDialog(
        context,
        order: o,
        services: c.services,
        employees: c.employees,
      );
      if (r == null) return;
      final err = await c.updateOrder(
        o,
        plateNumber: r.plateNumber,
        serviceIds: r.serviceIds,
        employeeId: r.employeeId,
      );
      _toast(messenger, err ?? '訂單已更新');
    },
    onDelete: () async {
      final ok = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('刪除訂單'),
          content: Text('確定要刪除 ${o.plateNumber} 的訂單嗎？此動作無法復原。'),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消'),
            ),
            FilledButton(
              key: const Key('confirm-delete'),
              style: FilledButton.styleFrom(
                backgroundColor: Theme.of(ctx).colorScheme.error,
              ),
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('刪除'),
            ),
          ],
        ),
      );
      if (ok != true) return;
      final err = await c.deleteOrder(o);
      _toast(messenger, err ?? '訂單已刪除');
    },
  );
}

class _FormPane extends StatelessWidget {
  const _FormPane();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
          child: Text(
            '新增現場訂單',
            style: Theme.of(context).textTheme.titleLarge
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
        ),
        Expanded(
          child: OrderForm(
            services: c.services,
            employees: c.employees,
            onSubmit: c.createAndPay,
          ),
        ),
      ],
    );
  }
}

Future<bool> _confirmCash(BuildContext context, OnlineReservation r) async {
  final ok = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: const Text('現場收款'),
      content: Text(
        '${r.plateNumber}・${r.serviceName}\n'
        '請向客人收取現金 ${formatMoney(r.totalAmount)}',
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(ctx, false),
          child: const Text('取消'),
        ),
        FilledButton(
          key: const Key('confirm-cash'),
          onPressed: () => Navigator.pop(ctx, true),
          child: const Text('已收款'),
        ),
      ],
    ),
  );
  return ok == true;
}
