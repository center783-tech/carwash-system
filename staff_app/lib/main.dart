import 'package:flutter/material.dart';
import 'package:audioplayers/audioplayers.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:provider/provider.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

import 'api/api_client.dart';
import 'api/mock_staff_api.dart';
import 'api/photo_api.dart';
import 'api/staff_api.dart';
import 'api/staff_events.dart';
import 'api/totp_api.dart';
import 'config.dart';
import 'providers/auth_provider.dart';
import 'providers/console_provider.dart';
import 'providers/session_store.dart';
import 'screens/console_screen.dart';
import 'screens/login_screen.dart';
import 'screens/totp_setup_screen.dart';
import 'theme.dart';
import 'update/update_gate.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations(const [
    DeviceOrientation.landscapeLeft,
    DeviceOrientation.landscapeRight,
  ]);
  await SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  try {
    await WakelockPlus.enable();
  } catch (_) {
    // 部分裝置／模擬器不支援，忽略即可。
  }

  const store = SecureSessionStore();
  final client = ApiClient();
  final http = HttpStaffApi(client);
  final StaffApi staffApi = AppConfig.useMockStaff ? MockStaffApi(http) : http;
  final auth = AuthProvider(client, store)..restore();

  runApp(
    MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: auth),
        Provider<ApiClient>.value(value: client),
        Provider<StaffApi>.value(value: staffApi),
        Provider<PhotoApi>.value(value: PhotoApi(client)),
        Provider<TotpApi>.value(value: TotpApi(client)),
        Provider<SessionStore>.value(value: store),
      ],
      child: const CarwashStaffApp(),
    ),
  );
}

class CarwashStaffApp extends StatelessWidget {
  const CarwashStaffApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '現場操作台',
      debugShowCheckedModeBanner: false,
      theme: buildTheme(),
      // 日期選擇器等內建元件使用繁體中文
      locale: const Locale('zh', 'TW'),
      supportedLocales: const [Locale('zh', 'TW')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      home: UpdateGate(
        child: _ExitGuard(
          child: Consumer<AuthProvider>(
            builder: (context, auth, _) => switch (auth.status) {
              AuthStatus.unknown => const Scaffold(
                body: Center(child: CircularProgressIndicator()),
              ),
              AuthStatus.loggedOut => const LoginScreen(),
              // 系統要求先啟用兩步驟驗證：完成前其他 API 都會被後端擋下，只顯示設定畫面
              AuthStatus.loggedIn when auth.totpSetupRequired =>
                const TotpSetupScreen(forced: true),
              // 登出後重新進入會建立新的 ConsoleProvider，狀態不殘留。
              AuthStatus.loggedIn => ChangeNotifierProvider(
                create: (_) => ConsoleProvider(
                  context.read<StaffApi>(),
                  context.read<SessionStore>(),
                  onNewReservations: (_) => _playNewReservationSound(),
                  // 示範資料模式沒有後端可以推播
                  events: AppConfig.useMockStaff
                      ? null
                      : StaffEvents(context.read<ApiClient>()),
                )..init(),
                child: const ConsoleScreen(),
              ),
            },
          ),
        ),
      ),
    );
  }
}

/// 首頁按返回鍵不直接退出，先跳確認視窗，避免現場誤觸把操作台關掉。
class _ExitGuard extends StatelessWidget {
  const _ExitGuard({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) async {
        if (didPop) return;
        final ok = await showDialog<bool>(
          context: context,
          builder: (ctx) => AlertDialog(
            title: const Text('退出程式'),
            content: const Text('確定要退出操作台嗎？'),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(ctx, false),
                child: const Text('取消'),
              ),
              FilledButton(
                key: const Key('confirm-exit'),
                onPressed: () => Navigator.pop(ctx, true),
                child: const Text('確定'),
              ),
            ],
          ),
        );
        if (ok == true) await SystemNavigator.pop();
      },
      child: child,
    );
  }
}

final _alertPlayer = AudioPlayer();

/// 新的線上預約進來時播提示音；播放失敗（裝置不支援等）不影響操作。
Future<void> _playNewReservationSound() async {
  try {
    await _alertPlayer.play(AssetSource('sounds/new_reservation.wav'));
  } catch (_) {}
}
