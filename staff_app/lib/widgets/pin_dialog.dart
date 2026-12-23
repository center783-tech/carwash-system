import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'close_when.dart';

/// 選操作人時輸入 PIN 碼；取消回傳 null。
Future<String?> showPinDialog(BuildContext context, String name,
        {Future<void>? closeWhen}) =>
    showDialog<String>(
        context: context,
        builder: (_) =>
            CloseWhen(signal: closeWhen, child: _PinDialog(name: name)));

/// controller 由對話框自己管理，關閉動畫結束後才釋放。
class _PinDialog extends StatefulWidget {
  const _PinDialog({required this.name});

  final String name;

  @override
  State<_PinDialog> createState() => _PinDialogState();
}

class _PinDialogState extends State<_PinDialog> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _submit() {
    if (_controller.text.length >= 4) Navigator.pop(context, _controller.text);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text('${widget.name} 的 PIN 碼'),
      content: SizedBox(
        width: 320,
        child: TextField(
          key: const Key('pin-input'),
          controller: _controller,
          autofocus: true,
          obscureText: true,
          keyboardType: TextInputType.number,
          maxLength: 6,
          inputFormatters: [FilteringTextInputFormatter.digitsOnly],
          style: const TextStyle(fontSize: 28, letterSpacing: 12),
          decoration: const InputDecoration(hintText: '4～6 位數字'),
          onSubmitted: (_) => _submit(),
        ),
      ),
      actions: [
        TextButton(
            onPressed: () => Navigator.pop(context), child: const Text('取消')),
        FilledButton(
            key: const Key('pin-confirm'),
            onPressed: _submit,
            child: const Text('確定')),
      ],
    );
  }
}
