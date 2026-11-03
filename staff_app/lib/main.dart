import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

import 'api/api_client.dart';
import 'api/mock_staff_api.dart';
import 'api/staff_api.dart';
import 'config.dart';
import 'providers/auth_provider.dart';
import 'providers/console_provider.dart';
import 'providers/session_store.dart';
import 'screens/console_screen.dart';
import 'screens/login_screen.dart';
import 'theme.dart';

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
  final StaffApi staffApi =
      AppConfig.useMockStaff ? MockStaffApi(http) : http;
  final auth = AuthProvider(client, store)..restore();

  runApp(MultiProvider(
    providers: [
      ChangeNotifierProvider.value(value: auth),
      Provider<StaffApi>.value(value: staffApi),
      Provider<SessionStore>.value(value: store),
    ],
    child: const CarwashStaffApp(),
  ));
}

class CarwashStaffApp extends StatelessWidget {
  const CarwashStaffApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '現場操作台',
      debugShowCheckedModeBanner: false,
      theme: buildTheme(),
      home: Consumer<AuthProvider>(
        builder: (context, auth, _) => switch (auth.status) {
          AuthStatus.unknown => const Scaffold(
              body: Center(child: CircularProgressIndicator())),
          AuthStatus.loggedOut => const LoginScreen(),
          // 登出後重新進入會建立新的 ConsoleProvider，狀態不殘留。
          AuthStatus.loggedIn => ChangeNotifierProvider(
              create: (_) => ConsoleProvider(
                context.read<StaffApi>(),
                context.read<SessionStore>(),
              )..init(),
              child: const ConsoleScreen(),
            ),
        },
      ),
    );
  }
}
