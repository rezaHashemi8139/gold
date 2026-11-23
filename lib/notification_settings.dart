import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// How often the background price notification is sent.
enum NotificationInterval {
  every30Minutes(Duration(minutes: 30), 'هر ۳۰ دقیقه'),
  hourly(Duration(hours: 1), 'هر ساعت'),
  off(null, 'خاموش');

  const NotificationInterval(this.frequency, this.label);

  /// null = notifications are off.
  final Duration? frequency;

  /// Shown in the settings page.
  final String label;

  /// What the app did before this setting existed.
  static const defaultValue = NotificationInterval.hourly;
}

const _key = 'notification_interval';

/// The saved choice, or [NotificationInterval.defaultValue] if there is none
/// or the store can't be reached.
Future<NotificationInterval> loadNotificationInterval() async {
  try {
    final saved = await SharedPreferencesAsync().getString(_key);
    return NotificationInterval.values.firstWhere(
      (i) => i.name == saved,
      orElse: () => NotificationInterval.defaultValue,
    );
  } catch (e) {
    debugPrint('Loading notification interval failed: $e');
    return NotificationInterval.defaultValue;
  }
}

Future<void> saveNotificationInterval(NotificationInterval interval) async {
  try {
    await SharedPreferencesAsync().setString(_key, interval.name);
  } catch (e) {
    debugPrint('Saving notification interval failed: $e');
  }
}
