import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';

import '../providers/auth_provider.dart';
import '../theme.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  late final _user = TextEditingController(
    text: context.read<AuthProvider>().rememberedUsername ?? '',
  );
  final _pass = TextEditingController();
  late bool _remember = context.read<AuthProvider>().rememberedUsername != null;
  final _code = TextEditingController();
  bool _useBackup = false;
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _user.dispose();
    _pass.dispose();
    _code.dispose();
    super.dispose();
  }

  /// 兩步驟驗證第二步：6 位數驗證碼，或備用碼（10 碼，可含 -）。
  bool get _codeReady => _useBackup
      ? _code.text.replaceAll(RegExp(r'[-\s]'), '').length == 10
      : RegExp(r'^\d{6}$').hasMatch(_code.text);

  Future<void> _verify() async {
    if (_busy || !_codeReady) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    final err = await context.read<AuthProvider>().verifyTotp(_code.text);
    if (!mounted) return;
    setState(() {
      _busy = false;
      _error = err;
      if (err != null) _code.clear();
    });
  }

  void _backToPassword() {
    context.read<AuthProvider>().cancelTotp();
    setState(() {
      _code.clear();
      _useBackup = false;
      _error = null;
    });
  }

  List<Widget> _totpFields() => [
    Text(
      _useBackup
          ? '請輸入一組尚未使用的備用碼。'
          : '請開啟 Google Authenticator，輸入目前顯示的 6 位數驗證碼。',
      textAlign: TextAlign.center,
    ),
    const SizedBox(height: 14),
    TextField(
      key: const Key('totp-code'),
      controller: _code,
      autofocus: true,
      autocorrect: false,
      keyboardType: _useBackup ? TextInputType.text : TextInputType.number,
      maxLength: _useBackup ? 16 : 6,
      textAlign: TextAlign.center,
      style: const TextStyle(fontSize: 24, letterSpacing: 6),
      inputFormatters: _useBackup
          ? null
          : [FilteringTextInputFormatter.digitsOnly],
      onChanged: (_) => setState(() {}),
      onSubmitted: (_) => _verify(),
      decoration: InputDecoration(
        labelText: _useBackup ? '備用碼' : '驗證碼',
        counterText: '',
      ),
    ),
    if (_error != null) ...[
      const SizedBox(height: 8),
      Text(
        _error!,
        key: const Key('login-error'),
        style: TextStyle(color: Theme.of(context).colorScheme.error),
      ),
    ],
    const SizedBox(height: 14),
    FilledButton(
      key: const Key('totp-submit'),
      onPressed: _busy || !_codeReady ? null : _verify,
      child: _busy
          ? const SizedBox(
              width: 24,
              height: 24,
              child: CircularProgressIndicator(strokeWidth: 3),
            )
          : const Text('驗證並登入'),
    ),
    TextButton(
      key: const Key('totp-toggle-backup'),
      onPressed: () => setState(() {
        _useBackup = !_useBackup;
        _code.clear();
        _error = null;
      }),
      child: Text(_useBackup ? '改用驗證碼' : '使用備用碼'),
    ),
    TextButton(
      key: const Key('totp-back'),
      onPressed: _backToPassword,
      child: const Text('返回'),
    ),
  ];

  Future<void> _submit() async {
    if (_busy) return;
    if (_user.text.trim().isEmpty || _pass.text.isEmpty) {
      setState(() => _error = '請輸入帳號與密碼');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    final err = await context.read<AuthProvider>().login(
      _user.text.trim(),
      _pass.text,
      remember: _remember,
    );
    if (!mounted) return;
    setState(() {
      _busy = false;
      _error = err;
    });
  }

  @override
  Widget build(BuildContext context) {
    final totp = context.watch<AuthProvider>().totpPending;
    return Scaffold(
      backgroundColor: AppColors.ink,
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 420),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(28),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text(
                      '現場操作台',
                      textAlign: TextAlign.center,
                      style: Theme.of(context).textTheme.headlineMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      totp ? '請輸入兩步驟驗證碼' : '請使用 STAFF 帳號登入',
                      textAlign: TextAlign.center,
                      style: const TextStyle(color: AppColors.grey),
                    ),
                    const SizedBox(height: 24),
                    if (totp) ..._totpFields(),
                    if (!totp) ...[
                      TextField(
                        key: const Key('login-username'),
                        controller: _user,
                        textInputAction: TextInputAction.next,
                        autocorrect: false,
                        decoration: const InputDecoration(labelText: '帳號'),
                      ),
                      const SizedBox(height: 14),
                      TextField(
                        key: const Key('login-password'),
                        controller: _pass,
                        obscureText: true,
                        onSubmitted: (_) => _submit(),
                        decoration: const InputDecoration(labelText: '密碼'),
                      ),
                      CheckboxListTile(
                        key: const Key('login-remember'),
                        value: _remember,
                        onChanged: (v) =>
                            setState(() => _remember = v ?? false),
                        controlAffinity: ListTileControlAffinity.leading,
                        contentPadding: EdgeInsets.zero,
                        title: const Text('記住帳號'),
                      ),
                    ],
                    if (_error != null && !totp) ...[
                      const SizedBox(height: 14),
                      Text(
                        _error!,
                        key: const Key('login-error'),
                        style: TextStyle(
                          color: Theme.of(context).colorScheme.error,
                        ),
                      ),
                    ],
                    const SizedBox(height: 22),
                    if (!totp)
                      FilledButton(
                        key: const Key('login-submit'),
                        onPressed: _busy ? null : _submit,
                        child: _busy
                            ? const SizedBox(
                                width: 24,
                                height: 24,
                                child: CircularProgressIndicator(
                                  strokeWidth: 3,
                                ),
                              )
                            : const Text('登入'),
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
