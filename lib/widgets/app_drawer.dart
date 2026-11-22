import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../router.dart';
import '../theme_mode.dart';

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
          const Divider(),
          const _ThemeModePicker(),
        ],
      ),
    );
  }
}

/// Light / dark / follow-the-phone switch at the bottom of the menu.
class _ThemeModePicker extends StatelessWidget {
  const _ThemeModePicker();

  @override
  Widget build(BuildContext context) {
    final controller = ThemeModeScope.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('حالت نمایش', style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 8),
          SizedBox(
            width: double.infinity,
            child: SegmentedButton<ThemeMode>(
              showSelectedIcon: false,
              segments: const [
                ButtonSegment(
                  value: ThemeMode.light,
                  icon: Icon(Icons.light_mode_outlined),
                  label: Text('روشن'),
                ),
                ButtonSegment(
                  value: ThemeMode.dark,
                  icon: Icon(Icons.dark_mode_outlined),
                  label: Text('تیره'),
                ),
                ButtonSegment(
                  value: ThemeMode.system,
                  icon: Icon(Icons.brightness_auto_outlined),
                  label: Text('سیستم'),
                ),
              ],
              selected: {controller.value},
              onSelectionChanged: (s) => controller.set(s.single),
            ),
          ),
        ],
      ),
    );
  }
}
