import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../models/pricing.dart';
import '../models/reservation.dart';
import '../providers/auth_provider.dart';
import '../providers/console_provider.dart';
import '../theme.dart';
import '../widgets/order_edit_dialog.dart';
import '../widgets/order_form.dart';
import '../widgets/queue_tile.dart';
import '../widgets/reservation_tile.dart';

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
          const Text('現場操作台',
              style: TextStyle(
                  color: Colors.white,
                  fontSize: 22,
                  fontWeight: FontWeight.w700)),
          const SizedBox(width: 24),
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
                    DropdownMenuItem(value: e.id, child: Text(e.name)),
                ],
                onChanged: (v) => c.setOperator(v),
              ),
            ),
          ),
          const Spacer(),
          const _Clock(),
          const SizedBox(width: 16),
          const Icon(Icons.account_circle, color: Colors.white),
          const SizedBox(width: 6),
          Text(context.watch<AuthProvider>().username ?? '',
              key: const Key('current-user'),
              style: const TextStyle(color: Colors.white, fontSize: 18)),
          const SizedBox(width: 8),
          OutlinedButton.icon(
            key: const Key('logout-button'),
            style: OutlinedButton.styleFrom(
                foregroundColor: Colors.white,
                side: const BorderSide(color: Colors.white70)),
            onPressed: () => _confirmLogout(context),
            icon: const Icon(Icons.logout),
            label: const Text('登出'),
          ),
        ],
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
            child: const Text('取消')),
        FilledButton(
            key: const Key('confirm-logout'),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('登出')),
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
    final date = DateFormat('yyyy/MM/dd').format(_now);
    final time = DateFormat('HH:mm:ss').format(_now);
    return Text('$date（週${weekdays[_now.weekday - 1]}） $time',
        style: const TextStyle(color: Colors.white, fontSize: 18));
  }
}

/// 左欄：現場佇列／線上預約 兩個分頁。
class _QueuePane extends StatelessWidget {
  const _QueuePane();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    return DefaultTabController(
      length: 2,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          TabBar(
            labelStyle: const TextStyle(fontSize: 18, fontWeight: FontWeight.w700),
            unselectedLabelStyle: const TextStyle(fontSize: 18),
            tabs: [
              Tab(height: 56, text: '現場佇列（${c.orders.length}）'),
              Tab(height: 56, text: '線上預約（${c.reservations.length}）'),
            ],
          ),
          const Expanded(
            child: TabBarView(
              // 禁止左右滑動切換，避免誤觸佇列按鈕時跳頁。
              physics: NeverScrollableScrollPhysics(),
              children: [_WalkInList(), _ReservationList()],
            ),
          ),
        ],
      ),
    );
  }
}

class _ReservationList extends StatelessWidget {
  const _ReservationList();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    final messenger = ScaffoldMessenger.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (c.reservationError != null)
          Container(
            margin: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            padding: const EdgeInsets.all(12),
            color: const Color(0xFFFDECEA),
            child: Text(c.reservationError!,
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        Expanded(
          child: RefreshIndicator(
            onRefresh: c.refresh,
            child: c.reservations.isEmpty
                ? ListView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    children: const [
                      SizedBox(height: 120),
                      Center(
                          child: Text('今日沒有線上預約',
                              style: TextStyle(color: AppColors.grey))),
                    ],
                  )
                : ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: const EdgeInsets.all(16),
                    itemCount: c.reservations.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 10),
                    itemBuilder: (_, i) {
                      final r = c.reservations[i];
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
                          if (err != null) {
                            messenger
                              ..hideCurrentSnackBar()
                              ..showSnackBar(SnackBar(content: Text(err)));
                          }
                        },
                        onCollectCash: () async {
                          if (!await _confirmCash(context, r)) return;
                          final err = await c.runReservationAction(r,
                              action: ReservationAction.collectCash);
                          messenger
                            ..hideCurrentSnackBar()
                            ..showSnackBar(SnackBar(
                                content: Text(err ?? '已收款 ${r.plateNumber}')));
                        },
                      );
                    },
                  ),
          ),
        ),
      ],
    );
  }
}

class _WalkInList extends StatelessWidget {
  const _WalkInList();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    final messenger = ScaffoldMessenger.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (c.queueError != null)
          Container(
            margin: const EdgeInsets.symmetric(horizontal: 16),
            padding: const EdgeInsets.all(12),
            color: const Color(0xFFFDECEA),
            child: Text(c.queueError!,
                style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        Expanded(
          child: RefreshIndicator(
            onRefresh: c.refresh,
            child: c.orders.isEmpty
                ? ListView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    children: const [
                      SizedBox(height: 120),
                      Center(
                          child: Text('今日尚無訂單',
                              style: TextStyle(color: AppColors.grey))),
                    ],
                  )
                : ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: const EdgeInsets.all(16),
                    itemCount: c.orders.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 10),
                    itemBuilder: (_, i) {
                      final o = c.orders[i];
                      void toast(String? err, [String? ok]) {
                        final msg = err ?? ok;
                        if (msg == null) return;
                        messenger
                          ..hideCurrentSnackBar()
                          ..showSnackBar(SnackBar(content: Text(msg)));
                      }

                      return QueueTile(
                        order: o,
                        busy: c.busyOrderIds.contains(o.id),
                        onAction: () async => toast(await c.advance(o)),
                        onEdit: () async {
                          final r = await showOrderEditDialog(context,
                              order: o,
                              services: c.services,
                              employees: c.employees);
                          if (r == null) return;
                          toast(
                              await c.updateOrder(o,
                                  plateNumber: r.plateNumber,
                                  serviceIds: r.serviceIds,
                                  employeeId: r.employeeId),
                              '訂單已更新');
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
                                    child: const Text('取消')),
                                FilledButton(
                                    key: const Key('confirm-delete'),
                                    style: FilledButton.styleFrom(
                                        backgroundColor:
                                            Theme.of(ctx).colorScheme.error),
                                    onPressed: () => Navigator.pop(ctx, true),
                                    child: const Text('刪除')),
                              ],
                            ),
                          );
                          if (ok != true) return;
                          toast(await c.deleteOrder(o), '訂單已刪除');
                        },
                      );
                    },
                  ),
          ),
        ),
      ],
    );
  }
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
          child: Text('新增現場訂單',
              style: Theme.of(context)
                  .textTheme
                  .titleLarge
                  ?.copyWith(fontWeight: FontWeight.w700)),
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
      content: Text('${r.plateNumber}・${r.serviceName}\n'
          '請向客人收取現金 ${formatMoney(r.totalAmount)}'),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('取消')),
        FilledButton(
            key: const Key('confirm-cash'),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('已收款')),
      ],
    ),
  );
  return ok == true;
}
