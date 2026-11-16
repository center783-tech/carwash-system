import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';

import '../api/api_exception.dart';
import '../api/photo_api.dart';
import '../api/staff_api.dart';
import '../models/daily_summary.dart';
import '../models/order.dart';
import '../models/order_photo.dart';
import '../models/plate.dart';
import '../models/reservation.dart';
import '../theme.dart';
import '../widgets/order_photos_dialog.dart';
import '../widgets/queue_tile.dart';
import '../widgets/reservation_tile.dart';
import '../widgets/summary_bar.dart';
import '../widgets/tile_list.dart';

/// 歷史訂單：依日期查看現場訂單與線上預約，唯讀（洗車前照片仍可補拍、刪除）。
class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key, required this.api, this.operatorId});

  final StaffApi api;

  /// 上傳照片時記錄的操作人。
  final int? operatorId;

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  // 預設看昨天；今天的單在操作台就看得到。
  DateTime _date = DateUtils.addDaysToDate(
    DateUtils.dateOnly(DateTime.now()),
    -1,
  );
  bool _loading = true;
  List<Order> _orders = const [];
  List<OnlineReservation> _reservations = const [];
  String? _orderError;
  String? _reservationError;
  String _plateQuery = '';

  @override
  void initState() {
    super.initState();
    _load();
  }

  void _photos(PhotoOrderType type, int id, String plate) =>
      showOrderPhotosDialog(
        context,
        api: context.read<PhotoApi>(),
        type: type,
        orderId: id,
        plateNumber: plate,
        operatorId: widget.operatorId,
      );

  bool get _isToday => DateUtils.isSameDay(_date, DateTime.now());

  Future<void> _load() async {
    final date = _date;
    setState(() => _loading = true);
    // 兩邊各自載入，一邊失敗不影響另一邊。
    List<Order> orders = const [];
    List<OnlineReservation> reservations = const [];
    String? orderError, reservationError;
    try {
      orders = await widget.api.ordersOn(date);
    } on ApiException catch (e) {
      orderError = e.message;
    }
    try {
      reservations = await widget.api.reservationsOn(date);
    } on ApiException catch (e) {
      reservationError = e.message;
    }
    // 載入途中又換了日期，丟掉舊結果。
    if (!mounted || date != _date) return;
    setState(() {
      _orders = orders;
      _reservations = reservations;
      _orderError = orderError;
      _reservationError = reservationError;
      _loading = false;
    });
  }

  void _setDate(DateTime d) {
    _date = DateUtils.dateOnly(d);
    _load();
  }

  Future<void> _pickDate() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: _date,
      firstDate: DateTime(now.year - 3),
      lastDate: now,
    );
    if (picked != null) _setDate(picked);
  }

  @override
  Widget build(BuildContext context) {
    const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
    final label =
        '${DateFormat('yyyy/MM/dd').format(_date)}（週${weekdays[_date.weekday - 1]}）';
    return Scaffold(
      appBar: AppBar(
        backgroundColor: AppColors.ink,
        foregroundColor: Colors.white,
        title: const Text(
          '歷史訂單',
          style: TextStyle(fontSize: 22, fontWeight: FontWeight.w700),
        ),
        actions: [
          IconButton(
            key: const Key('history-prev-day'),
            tooltip: '前一天',
            iconSize: 32,
            onPressed: () => _setDate(DateUtils.addDaysToDate(_date, -1)),
            icon: const Icon(Icons.chevron_left),
          ),
          TextButton.icon(
            key: const Key('history-pick-date'),
            style: TextButton.styleFrom(foregroundColor: Colors.white),
            onPressed: _pickDate,
            icon: const Icon(Icons.calendar_month),
            label: Text(label, style: const TextStyle(fontSize: 18)),
          ),
          IconButton(
            key: const Key('history-next-day'),
            tooltip: '後一天',
            iconSize: 32,
            onPressed: _isToday
                ? null
                : () => _setDate(DateUtils.addDaysToDate(_date, 1)),
            icon: const Icon(Icons.chevron_right),
          ),
          const SizedBox(width: 16),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _buildBody(),
    );
  }

  Widget _buildBody() {
    final orders = _orders
        .where((o) => plateMatches(o.plateNumber, _plateQuery))
        .toList();
    final reservations = _reservations
        .where((r) => plateMatches(r.plateNumber, _plateQuery))
        .toList();
    final empty = _plateQuery.trim().isEmpty ? null : '找不到符合的車牌';
    return DefaultTabController(
      length: 2,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // 統計整天的單，不受車牌搜尋影響。
          SummaryBar(summary: DailySummary.of(_orders, _reservations)),
          const Divider(height: 1),
          TabBar(
            labelStyle: const TextStyle(
              fontSize: 18,
              fontWeight: FontWeight.w700,
            ),
            unselectedLabelStyle: const TextStyle(fontSize: 18),
            tabs: [
              Tab(height: 56, text: '現場訂單（${orders.length}）'),
              Tab(height: 56, text: '線上預約（${reservations.length}）'),
            ],
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: Align(
              alignment: Alignment.centerLeft,
              child: PlateSearchField(
                onChanged: (v) => setState(() => _plateQuery = v),
              ),
            ),
          ),
          Expanded(
            child: TabBarView(
              physics: const NeverScrollableScrollPhysics(),
              children: [
                TileList(
                  error: _orderError,
                  emptyText: empty ?? '這天沒有現場訂單',
                  onRefresh: _load,
                  itemCount: orders.length,
                  itemBuilder: (_, i) => QueueTile(
                    order: orders[i],
                    onPhotos: () => _photos(
                      PhotoOrderType.walkIn,
                      orders[i].id,
                      orders[i].plateNumber,
                    ),
                  ),
                ),
                TileList(
                  error: _reservationError,
                  emptyText: empty ?? '這天沒有線上預約',
                  onRefresh: _load,
                  itemCount: reservations.length,
                  itemBuilder: (_, i) => ReservationTile(
                    reservation: reservations[i],
                    onPhotos: () => _photos(
                      PhotoOrderType.reservation,
                      reservations[i].id,
                      reservations[i].plateNumber,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
