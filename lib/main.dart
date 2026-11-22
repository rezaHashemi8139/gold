import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:go_router/go_router.dart';

import 'background.dart';
import 'notifications.dart';
import 'prices.dart';
import 'router.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const MyApp());
  _setUpHourlyNotifications();
}

/// Runs after the UI is up, so the permission dialog appears over the app.
Future<void> _setUpHourlyNotifications() async {
  try {
    await initNotifications();
    await requestNotificationPermission();
    await initBackgroundUpdates();
  } catch (e) {
    debugPrint('Setting up hourly notifications failed: $e');
  }
}

class MyApp extends StatefulWidget {
  const MyApp({super.key, this.loadPrices = fetchPrices});

  /// Injectable so tests can supply fake data instead of hitting the network.
  final Future<Prices> Function() loadPrices;

  @override
  State<MyApp> createState() => _MyAppState();
}

class _MyAppState extends State<MyApp> {
  // Created once, so rebuilding the app doesn't reset navigation.
  late final GoRouter _router = createRouter(loadPrices: widget.loadPrices);

  @override
  void dispose() {
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp.router(
      title: 'طلا',
      debugShowCheckedModeBanner: false,
      routerConfig: _router,
      // Persian language + right-to-left layout for the whole app.
      locale: const Locale('fa', 'IR'),
      supportedLocales: const [Locale('fa', 'IR')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      theme: ThemeData(
        fontFamily: 'Vazirmatn',
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.amber),
      ),
    );
  }
}
