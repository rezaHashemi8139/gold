import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// The app's light / dark / follow-the-system setting, saved on the device.
class ThemeModeController extends ValueNotifier<ThemeMode> {
  ThemeModeController() : super(ThemeMode.system);

  static const _key = 'theme_mode';

  /// Restores the saved choice. Keeps "system" if nothing was saved or the
  /// store can't be reached (e.g. in tests without a fake store).
  Future<void> load() async {
    try {
      final saved = await SharedPreferencesAsync().getString(_key);
      value = ThemeMode.values.firstWhere(
        (m) => m.name == saved,
        orElse: () => ThemeMode.system,
      );
    } catch (e) {
      debugPrint('Loading theme mode failed: $e');
    }
  }

  /// Applies [mode] right away and remembers it for next time.
  Future<void> set(ThemeMode mode) async {
    value = mode;
    try {
      await SharedPreferencesAsync().setString(_key, mode.name);
    } catch (e) {
      debugPrint('Saving theme mode failed: $e');
    }
  }
}

/// Makes the [ThemeModeController] reachable from any page, e.g. the menu:
/// `ThemeModeScope.of(context).set(ThemeMode.dark)`.
class ThemeModeScope extends InheritedNotifier<ThemeModeController> {
  const ThemeModeScope({
    super.key,
    required ThemeModeController controller,
    required super.child,
  }) : super(notifier: controller);

  static ThemeModeController of(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<ThemeModeScope>()!
      .notifier!;
}

ThemeData buildTheme(Brightness brightness) => ThemeData(
  fontFamily: 'Vazirmatn',
  colorScheme: ColorScheme.fromSeed(
    seedColor: Colors.amber,
    brightness: brightness,
  ),
);
