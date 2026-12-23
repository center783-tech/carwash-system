import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../api/photo_api.dart';
import '../api/staff_api.dart';
import '../config.dart';
import '../models/order.dart';
import '../models/order_photo.dart';
import '../models/pricing.dart';
import '../models/reservation.dart';
import '../providers/auth_provider.dart';
import '../providers/console_provider.dart';
import '../theme.dart';
import '../widgets/close_when.dart';
import '../widgets/order_edit_dialog.dart';
import '../widgets/order_form.dart';
import '../widgets/order_photos_dialog.dart';
import '../widgets/pin_dialog.dart';
import '../widgets/queue_tile.dart';
import '../widgets/reservation_cancel_dialog.dart';
import '../widgets/reservation_tile.dart';
import '../widgets/summary_bar.dart';
import '../widgets/tile_list.dart';
import 'history_screen.dart';
import 'totp_setup_screen.dart';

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
          if (context.watch<AuthProvider>().branchName != null) ...[
            Container(
              key: const Key('current-branch'),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                border: Border.all(color: Colors.white70),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                context.watch<AuthProvider>().branchName!,
                style: const TextStyle(color: Colors.white, fontSize: 16),
              ),
            ),
            const SizedBox(width: 12),
          ],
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
                builder: (_) => HistoryScreen(
                  api: context.read<StaffApi>(),
                  operatorId: context.read<ConsoleProvider>().operatorId,
                ),
              ),
            ),
            icon: const Icon(Icons.history),
            label: const Text('歷史訂單'),
          ),
          if (context.watch<AuthProvider>().canSetupTotp) ...[
            const SizedBox(width: 8),
            IconButton(
              key: const Key('security-button'),
              tooltip: '帳號安全（兩步驟驗證）',
              color: Colors.white,
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => const TotpSetupScreen()),
              ),
              icon: const Icon(Icons.shield_outlined),
            ),
          ],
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

/// 有設定 PIN 的員工要先驗證才能切換為操作人；PIN 錯誤時提示並回傳錯誤訊息。
Future<String?> _selectOperator(
  BuildContext context,
  ConsoleProvider c,
  int? id,
) async {
  if (id == null || id == c.operatorId) return null;
  final messenger = ScaffoldMessenger.of(context);
  final emp = c.employees.firstWhere((e) => e.id == id);
  if (emp.hasPin) {
    final pin = await showPinDialog(context, emp.name, closeWhen: c.closed);
    if (pin == null) return null;
    final err = await c.verifyPin(id, pin);
    if (err != null) {
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(SnackBar(content: Text(err)));
      return err;
    }
  }
  await c.setOperator(id);
  return null;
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
    final live = c.liveConnected;
    return Tooltip(
      message: error
          ? '連線異常，畫面可能不是最新資料，點一下重試'
          : live
              ? '即時連線中：有新預約或變動會立刻更新'
              : '每 ${AppConfig.refreshInterval.inSeconds} 秒自動更新，點一下立即重新整理',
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
                error
                    ? Icons.cloud_off
                    : live
                        ? Icons.bolt
                        : Icons.cloud_done,
                key: Key(live ? 'sync-live' : 'sync-poll'),
                color: Colors.white,
                size: 20,
              ),
              const SizedBox(width: 6),
              Text(
                error ? '連線異常・$time' : live ? '即時・$time' : time,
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
        if (c.pendingOrders.isNotEmpty) const _PendingBanner(),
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
                // 選取狀態只用邊框與背景表示，不顯示打勾。
                showCheckmark: false,
                selectedColor: AppColors.rinse.withValues(alpha: 0.12),
                side: BorderSide(
                    color: c.hideFinished
                        ? AppColors.rinse
                        : AppColors.grey.withValues(alpha: 0.5),
                    width: c.hideFinished ? 2 : 1),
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

/// 斷網時暫存在平板、還沒上傳的現場訂單。上傳失敗（非網路問題）的可以重試或放棄。
class _PendingBanner extends StatelessWidget {
  const _PendingBanner();

  @override
  Widget build(BuildContext context) {
    final c = context.watch<ConsoleProvider>();
    final items = c.pendingOrders;
    final failed = items.where((p) => p.error != null).toList();
    return Container(
      key: const Key('pending-banner'),
      color: const Color(0xFFFFF4E0),
      padding: const EdgeInsets.fromLTRB(16, 8, 8, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const Icon(Icons.cloud_upload_outlined, color: AppColors.wax),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  '${items.length} 筆離線訂單待上傳：'
                  '${items.map((p) => p.order.plateNumber).join('、')}',
                  style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
                ),
              ),
              TextButton(
                key: const Key('pending-retry'),
                onPressed: c.refresh,
                child: const Text('立即上傳'),
              ),
            ],
          ),
          for (final p in failed)
            Row(
              children: [
                const SizedBox(width: 32),
                Expanded(
                  child: Text('${p.order.plateNumber} 上傳失敗：${p.error}',
                      style: TextStyle(color: Theme.of(context).colorScheme.error)),
                ),
                TextButton(
                  onPressed: () => c.retryPending(p),
                  child: const Text('重試'),
                ),
                TextButton(
                  onPressed: () async {
                    final ok = await showDialog<bool>(
                      context: context,
                      builder: (ctx) => AlertDialog(
                        title: const Text('放棄這筆離線訂單'),
                        content: Text('${p.order.plateNumber} 這筆訂單不會上傳到系統，'
                            '現金請另外記錄。確定放棄嗎？'),
                        actions: [
                          TextButton(
                              onPressed: () => Navigator.pop(ctx, false),
                              child: const Text('取消')),
                          FilledButton(
                              onPressed: () => Navigator.pop(ctx, true),
                              child: const Text('放棄')),
                        ],
                      ),
                    );
                    if (ok == true) await c.discardPending(p);
                  },
                  child: const Text('放棄'),
                ),
              ],
            ),
        ],
      ),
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
    onCancel: () => _cancelReservation(context, c, r),
    cancelEnabled: c.cancellingReservationId == null,
    cancelling: c.cancellingReservationId == r.id,
    onPhotos: () => showOrderPhotosDialog(
      context,
      api: context.read<PhotoApi>(),
      type: PhotoOrderType.reservation,
      orderId: r.id,
      plateNumber: r.plateNumber,
      operatorId: c.operatorId,
    ),
  );
}

/// 取消預約：和刪除訂單一樣要先有操作人（有 PIN 的要驗證），再確認。
Future<void> _cancelReservation(
  BuildContext context,
  ConsoleProvider c,
  OnlineReservation r,
) async {
  final messenger = ScaffoldMessenger.of(context);
  // 處理期間列表可能更新、這一列可能消失，視窗改掛在 Navigator 上才一定跳得出來
  final root = Navigator.of(context, rootNavigator: true).context;
  final outcome = await c.cancelReservation(
    r,
    ensureOperator: () async =>
        root.mounted ? await _pickOperator(root, c) : '請先選擇操作人',
    confirm: (current) async =>
        root.mounted &&
        await confirmCancelReservation(root, current, closeWhen: c.closed),
  );
  if (outcome == null) return;
  if (messenger.mounted) _toast(messenger, outcome.message);
  if (outcome.lines.isNotEmpty && root.mounted) {
    // 加上車牌，登出後或列表更新後仍看得出是哪一筆
    await showCancelResultDialog(
        root, '${r.plateNumber} ${outcome.title}', outcome.lines);
  }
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
    onPhotos: () => showOrderPhotosDialog(
      context,
      api: context.read<PhotoApi>(),
      type: PhotoOrderType.walkIn,
      orderId: o.id,
      plateNumber: o.plateNumber,
      operatorId: c.operatorId,
    ),
    onEdit: () async {
      final r = await showOrderEditDialog(
        context,
        order: o,
        services: c.services,
        employees: c.employees,
      );
      if (r == null || !context.mounted) return;
      final err = await c.updateOrder(
        o,
        plateNumber: r.plateNumber,
        serviceIds: r.serviceIds,
        employeeId: r.employeeId,
        confirm: (m) => _confirmForce(context, m),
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
    // 標題放在表單第一列（與車牌類型同列），節省高度
    return OrderForm(
      services: c.services,
      employees: c.employees,
      onSubmit: (o) async {
        // 還沒選操作人（例如剛重裝 App）：直接在這裡選，不用回到上方下拉選單
        if (c.operatorId == null) {
          final err = await _pickOperator(context, c);
          if (err != null) return err;
        }
        if (!context.mounted) return null;
        return c.createAndPay(o, confirm: (m) => _confirmForce(context, m));
      },
      loadAvailability: c.availability,
      lookupCustomer: c.lookupCustomer,
      successText: () => c.lastSubmitQueued
          ? '網路中斷：訂單已暫存在平板，恢復連線後會自動上傳'
          : '訂單已建立並完成收款',
    );
  }
}

/// 跳出員工名單選操作人（有 PIN 的要輸入）；選好回傳 null，否則回傳要顯示的訊息。
Future<String?> _pickOperator(BuildContext context, ConsoleProvider c) async {
  if (c.employees.isEmpty) await c.reloadEmployees();
  if (!context.mounted) return null;
  if (c.employees.isEmpty) return '讀不到員工名單，請確認網路連線後再試一次';
  final id = await showDialog<int>(
    context: context,
    builder: (ctx) => CloseWhen(
      signal: c.closed,
      child: SimpleDialog(
        key: const Key('operator-picker'),
        title: const Text('請先選擇操作人'),
        children: [
          for (final e in c.employees)
            SimpleDialogOption(
              onPressed: () => Navigator.pop(ctx, e.id),
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
              child: Row(
                children: [
                  Expanded(
                    child: Text(e.name, style: const TextStyle(fontSize: 18)),
                  ),
                  if (e.hasPin)
                    const Icon(Icons.lock_outline, size: 18, color: AppColors.grey),
                ],
              ),
            ),
        ],
      ),
    ),
  );
  if (id == null || !context.mounted) return '請先選擇操作人';
  final err = await _selectOperator(context, c, id);
  return c.operatorId == null ? (err ?? '請先選擇操作人') : null;
}

/// 車位已滿或員工正在忙：讓現場人員決定要不要照樣建立／指派。
Future<bool> _confirmForce(BuildContext context, String message) async {
  final ok = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: const Text('請確認'),
      content: Text(message),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(ctx, false),
          child: const Text('取消'),
        ),
        FilledButton(
          key: const Key('confirm-force'),
          onPressed: () => Navigator.pop(ctx, true),
          child: const Text('仍要繼續'),
        ),
      ],
    ),
  );
  return ok == true;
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
