import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// How often the regular gold price notification is sent.
///
/// Every frequency is a multiple of 15 minutes, so all of them line up with
/// the negative-bubble check grid (see notification_schedule.dart).
enum NotificationInterval {
  every15Minutes(Duration(minutes: 15), 'هر ۱۵ دقیقه'),
  every30Minutes(Duration(minutes: 30), 'هر ۳۰ دقیقه'),
  every45Minutes(Duration(minutes: 45), 'هر ۴۵ دقیقه'),
  hourly(Duration(hours: 1), 'هر ساعت'),
  every2Hours(Duration(hours: 2), 'هر ۲ ساعت'),
  every5Hours(Duration(hours: 5), 'هر ۵ ساعت'),
  every10Hours(Duration(hours: 10), 'هر ۱۰ ساعت'),
  every12Hours(Duration(hours: 12), 'هر ۱۲ ساعت'),
  off(null, 'خاموش');

  // Don't rename the values: their names are what's saved on the phone.

  const NotificationInterval(this.frequency, this.label);

  /// null = regular notifications are off.
  final Duration? frequency;

  /// Shown in the settings page.
  final String label;

  /// What the app did before this setting existed.
  static const defaultValue = NotificationInterval.hourly;
}

const _intervalKey = 'notification_interval';
const _anchorKey = 'notification_anchor';
const _negativeAlertKey = 'negative_bubble_alert_enabled';

/// Used when no anchor was ever saved. Any full hour works for intervals that
/// divide an hour or a day (15m … 1h, 2h, 12h).
final _defaultAnchor = DateTime(2024);

/// The start of the hour after [now], e.g. 13:20 -> 14:00.
DateTime nextFullHour(DateTime now) =>
    DateTime(now.year, now.month, now.day, now.hour + 1);

/// The saved choice, or [NotificationInterval.defaultValue] if there is none
/// or the store can't be reached.
Future<NotificationInterval> loadNotificationInterval() async {
  try {
    final saved = await SharedPreferencesAsync().getString(_intervalKey);
    return NotificationInterval.values.firstWhere(
      (i) => i.name == saved,
      orElse: () => NotificationInterval.defaultValue,
    );
  } catch (e) {
    debugPrint('Loading notification interval failed: $e');
    return NotificationInterval.defaultValue;
  }
}

/// Saves the interval and restarts its schedule at the next full hour, so
/// e.g. "every 5 hours" picked at 13:20 notifies at 14:00, 19:00, 00:00 …
Future<void> saveNotificationInterval(
  NotificationInterval interval, {
  DateTime? now,
}) async {
  try {
    final prefs = SharedPreferencesAsync();
    await prefs.setString(_intervalKey, interval.name);
    await prefs.setInt(
      _anchorKey,
      nextFullHour(now ?? DateTime.now()).millisecondsSinceEpoch,
    );
  } catch (e) {
    debugPrint('Saving notification interval failed: $e');
  }
}

/// The moment the regular schedule is counted from (always on a full hour).
Future<DateTime> loadNotificationAnchor() async {
  try {
    final ms = await SharedPreferencesAsync().getInt(_anchorKey);
    if (ms != null) return DateTime.fromMillisecondsSinceEpoch(ms);
  } catch (e) {
    debugPrint('Loading notification anchor failed: $e');
  }
  return _defaultAnchor;
}

/// Whether the "bubble turned negative" alert is on. On by default, like
/// before this setting existed.
Future<bool> loadNegativeBubbleAlertEnabled() async {
  try {
    return await SharedPreferencesAsync().getBool(_negativeAlertKey) ?? true;
  } catch (e) {
    debugPrint('Loading negative bubble setting failed: $e');
    return true;
  }
}

Future<void> saveNegativeBubbleAlertEnabled(bool enabled) async {
  try {
    await SharedPreferencesAsync().setBool(_negativeAlertKey, enabled);
  } catch (e) {
    debugPrint('Saving negative bubble setting failed: $e');
  }
}
