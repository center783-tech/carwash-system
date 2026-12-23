import 'package:flutter/material.dart';

/// 包住對話框內容：[signal] 完成（例如登出）時自動關閉，視窗不會留在登入畫面上。
class CloseWhen extends StatefulWidget {
  const CloseWhen({super.key, required this.signal, required this.child});

  final Future<void>? signal;
  final Widget child;

  @override
  State<CloseWhen> createState() => _CloseWhenState();
}

class _CloseWhenState extends State<CloseWhen> {
  @override
  void initState() {
    super.initState();
    widget.signal?.then((_) {
      if (!mounted) return;
      final route = ModalRoute.of(context);
      if (route != null && route.isActive) {
        Navigator.of(context).removeRoute(route);
      }
    });
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
