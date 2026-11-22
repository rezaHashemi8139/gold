import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../router.dart';

/// The side menu opened from the ☰ button. Add a ListTile here for each new
/// page you add in router.dart.
class AppDrawer extends StatelessWidget {
  const AppDrawer({super.key});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final current = GoRouterState.of(context).uri.path;
    final router = GoRouter.of(context);

    void open(String route) {
      Navigator.of(context).pop(); // close the menu
      if (route != current) router.go(route);
    }

    return Drawer(
      child: ListView(
        padding: EdgeInsets.zero,
        children: [
          DrawerHeader(
            decoration: BoxDecoration(color: theme.colorScheme.inversePrimary),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Icon(Icons.diamond, size: 40, color: theme.colorScheme.primary),
                const SizedBox(height: 8),
                Text('طلا', style: theme.textTheme.headlineSmall),
                Text(
                  'قیمت لحظه‌ای و ماشین حساب طلا',
                  style: theme.textTheme.bodySmall,
                ),
              ],
            ),
          ),
          ListTile(
            // (A chart icon gets mirrored in RTL and looks like a falling price.)
            leading: const Icon(Icons.price_change_outlined),
            title: const Text('قیمت‌ها'),
            selected: current == Routes.home,
            onTap: () => open(Routes.home),
          ),
          ListTile(
            leading: const Icon(Icons.calculate_outlined),
            title: const Text('ماشین حساب طلا'),
            selected: current == Routes.calculator,
            onTap: () => open(Routes.calculator),
          ),
        ],
      ),
    );
  }
}
