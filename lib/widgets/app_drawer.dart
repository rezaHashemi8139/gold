import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:package_info_plus/package_info_plus.dart';

import '../prices.dart' show toPersianDigits;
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
      child: Column(
        children: [
          Expanded(child: _menu(context, theme, current, open)),
          const _AppFooter(),
        ],
      ),
    );
  }

  Widget _menu(
    BuildContext context,
    ThemeData theme,
    String current,
    void Function(String) open,
  ) {
    return ListView(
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
        ListTile(
          leading: const Icon(Icons.settings_outlined),
          title: const Text('تنظیمات'),
          selected: current == Routes.settings,
          onTap: () => open(Routes.settings),
        ),
        const Divider(),
        const _ThemeModePicker(),
      ],
    );
  }
}

/// Shown in the menu footer.
const developerName = 'رضا هاشمی';

/// App version and developer, in small text at the bottom of the menu.
class _AppFooter extends StatefulWidget {
  const _AppFooter();

  @override
  State<_AppFooter> createState() => _AppFooterState();
}

class _AppFooterState extends State<_AppFooter> {
  // Read once from the installed app (pubspec.yaml `version`).
  late final Future<PackageInfo> _info = PackageInfo.fromPlatform();

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final style = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
        child: FutureBuilder<PackageInfo>(
          future: _info,
          builder: (context, snapshot) {
            final version = snapshot.data?.version;
            return Text(
              [
                if (version != null) 'نسخه ${toPersianDigits(version)}',
                'توسعه‌دهنده: $developerName',
              ].join('  ·  '),
              style: style,
              textAlign: TextAlign.center,
            );
          },
        ),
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
              // Less side padding leaves room for icon + word in each third.
              style: const ButtonStyle(
                padding: WidgetStatePropertyAll(
                  EdgeInsets.symmetric(horizontal: 8),
                ),
              ),
              segments: const [
                ButtonSegment(
                  value: ThemeMode.light,
                  icon: Icon(Icons.light_mode_outlined),
                  label: _SegmentLabel('روشن'),
                ),
                ButtonSegment(
                  value: ThemeMode.dark,
                  icon: Icon(Icons.dark_mode_outlined),
                  label: _SegmentLabel('تیره'),
                ),
                ButtonSegment(
                  value: ThemeMode.system,
                  icon: Icon(Icons.brightness_auto_outlined),
                  label: _SegmentLabel('سیستم'),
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

/// A segment's word on a single line: shrinks a little if it doesn't fit
/// (narrow phone, large system font) instead of breaking mid-word.
class _SegmentLabel extends StatelessWidget {
  const _SegmentLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => FittedBox(
    fit: BoxFit.scaleDown,
    child: Text(text, maxLines: 1, softWrap: false),
  );
}
