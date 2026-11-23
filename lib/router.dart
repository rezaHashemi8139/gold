import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'pages/calculator_page.dart';
import 'pages/home_page.dart';
import 'pages/settings_page.dart';
import 'prices.dart';

/// Addresses of all pages in the app.
///
/// To add a page:
///   1. Create it in lib/pages/, e.g. lib/pages/settings_page.dart
///      (give its Scaffold `endDrawer: const AppDrawer()` for the ☰ menu)
///   2. Add its address here, e.g. `static const settings = '/settings';`
///   3. Add a GoRoute for it in [createRouter] below
///   4. Add a menu item for it in lib/widgets/app_drawer.dart
///   Open it from code with `context.go(Routes.settings)`.
abstract final class Routes {
  static const home = '/';
  static const calculator = '/calculator';
  static const settings = '/settings';
}

GoRouter createRouter({required Future<Prices> Function() loadPrices}) {
  return GoRouter(
    initialLocation: Routes.home,
    routes: [
      GoRoute(
        path: Routes.home,
        builder: (context, state) => HomePage(loadPrices: loadPrices),
        // Pages nested here open on top of home, so Back returns to prices.
        routes: [
          GoRoute(
            path: 'calculator', // = Routes.calculator
            builder: (context, state) => const CalculatorPage(),
          ),
          GoRoute(
            path: 'settings', // = Routes.settings
            builder: (context, state) => const SettingsPage(),
          ),
        ],
      ),
    ],
    errorBuilder: (context, state) => const _NotFoundPage(),
  );
}

/// Shown if the app is asked to open an address that has no page.
class _NotFoundPage extends StatelessWidget {
  const _NotFoundPage();

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('طلا')),
      body: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text('صفحه پیدا نشد'),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: () => context.go(Routes.home),
              child: const Text('بازگشت به صفحه اصلی'),
            ),
          ],
        ),
      ),
    );
  }
}
