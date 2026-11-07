import 'package:flutter/material.dart';

import '../theme.dart';

/// 訂單列表的共用外框：錯誤訊息、下拉重新整理、空狀態。
class TileList extends StatelessWidget {
  const TileList({
    super.key,
    required this.error,
    required this.emptyText,
    required this.onRefresh,
    required this.itemCount,
    required this.itemBuilder,
  });

  final String? error;
  final String emptyText;
  final Future<void> Function() onRefresh;
  final int itemCount;
  final IndexedWidgetBuilder itemBuilder;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (error != null)
          Container(
            margin: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            padding: const EdgeInsets.all(12),
            color: const Color(0xFFFDECEA),
            child: Text(
              error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          ),
        Expanded(
          child: RefreshIndicator(
            onRefresh: onRefresh,
            child: itemCount == 0
                ? ListView(
                    physics: const AlwaysScrollableScrollPhysics(),
                    children: [
                      const SizedBox(height: 120),
                      Center(
                        child: Text(
                          emptyText,
                          style: const TextStyle(color: AppColors.grey),
                        ),
                      ),
                    ],
                  )
                : ListView.separated(
                    physics: const AlwaysScrollableScrollPhysics(),
                    padding: const EdgeInsets.all(16),
                    itemCount: itemCount,
                    separatorBuilder: (_, _) => const SizedBox(height: 10),
                    itemBuilder: itemBuilder,
                  ),
          ),
        ),
      ],
    );
  }
}

/// 車牌搜尋框。
class PlateSearchField extends StatefulWidget {
  const PlateSearchField({super.key, required this.onChanged});

  final ValueChanged<String> onChanged;

  @override
  State<PlateSearchField> createState() => _PlateSearchFieldState();
}

class _PlateSearchFieldState extends State<PlateSearchField> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 280,
      child: TextField(
        key: const Key('plate-search'),
        controller: _controller,
        textCapitalization: TextCapitalization.characters,
        decoration: InputDecoration(
          isDense: true,
          hintText: '搜尋車牌',
          prefixIcon: const Icon(Icons.search),
          suffixIcon: ListenableBuilder(
            listenable: _controller,
            builder: (_, _) => _controller.text.isEmpty
                ? const SizedBox.shrink()
                : IconButton(
                    tooltip: '清除',
                    icon: const Icon(Icons.clear),
                    onPressed: () {
                      _controller.clear();
                      widget.onChanged('');
                    },
                  ),
          ),
        ),
        onChanged: widget.onChanged,
      ),
    );
  }
}
