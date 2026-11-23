import 'dart:io' show Platform;

import 'package:android_alarm_manager_plus/android_alarm_manager_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:workmanager/workmanager.dart';

import 'bubble_alert.dart';
import 'notification_schedule.dart';
import 'notification_settings.dart';
import 'notifications.dart';
import 'prices.dart';

/// One alarm at a time: each run schedules the next one, at an exact clock
/// time (e.g. 5:00, 6:00, 7:00 for "every hour"). Android's periodic jobs
/// can't do that: they drift and run whenever the system likes.
const _priceCheckAlarmId = 18;

/// Earlier versions used a WorkManager periodic task with this name. It is
/// cancelled at start-up so old installs don't get two notifications.
const _oldWorkManagerTask = 'hourly-gold-price';

/// Runs in a background isolate when the alarm goes off, even when the app
/// is closed. Must be top-level and marked as an entry point.
@pragma('vm:entry-point')
Future<void> priceCheckAlarm(int id, Map<String, dynamic> params) async {
  try {
    await _runPriceCheck(regular: params['regular'] == true);
  } catch (e) {
    debugPrint('Background price check failed: $e');
  } finally {
    // Always line up the next run, even if this one failed.
    await scheduleNextPriceCheck();
  }
}

Future<void> _runPriceCheck({required bool regular}) async {
  final showRegular =
      regular && await loadNotificationInterval() != NotificationInterval.off;
  final alertOn = await loadNegativeBubbleAlertEnabled();
  if (!showRegular && !alertOn) return;

  final prices = await _fetchPricesWithRetry();
  await initNotifications();
  if (showRegular) await showGold18Notification(prices);
  if (alertOn) await checkNegativeBubble(prices);
}

/// Right after the phone wakes up the network may need a moment.
Future<Prices> _fetchPricesWithRetry() async {
  const attempts = 3;
  for (var i = 1; ; i++) {
    try {
      return await fetchPrices();
    } catch (e) {
      if (i == attempts) rethrow;
      debugPrint('Fetching prices failed (attempt $i), retrying: $e');
      await Future<void>.delayed(const Duration(seconds: 20));
    }
  }
}

/// Sets up the background checks with the saved settings. Safe to call on
/// every app start.
Future<void> initBackgroundUpdates() async {
  // iOS needs extra Xcode setup (BGTaskScheduler) before this can be enabled.
  if (!Platform.isAndroid) return;

  await AndroidAlarmManager.initialize();
  try {
    await Workmanager().initialize(_noopWorkManagerDispatcher);
    await Workmanager().cancelByUniqueName(_oldWorkManagerTask);
  } catch (e) {
    debugPrint('Cancelling the old WorkManager task failed: $e');
  }
  await scheduleNextPriceCheck();
}

/// Only here in case the old WorkManager task fires before it is cancelled.
@pragma('vm:entry-point')
void _noopWorkManagerDispatcher() {
  Workmanager().executeTask((task, inputData) async => true);
}

/// (Re)schedules the next background check from the saved settings, or
/// cancels it if everything is off. Called at start-up, after each run and
/// whenever a setting changes.
Future<void> scheduleNextPriceCheck() async {
  if (!Platform.isAndroid) return;

  final next = nextPriceCheck(
    now: DateTime.now(),
    interval: await loadNotificationInterval(),
    anchor: await loadNotificationAnchor(),
    negativeBubbleAlert: await loadNegativeBubbleAlertEnabled(),
  );
  if (next == null) {
    await AndroidAlarmManager.cancel(_priceCheckAlarmId);
    return;
  }

  // Without the exact-alarm permission an exact alarm is silently dropped,
  // so fall back to an inexact one (may arrive a few minutes late).
  final exact = await canScheduleExactAlarms();
  final ok = await AndroidAlarmManager.oneShotAt(
    next.time,
    _priceCheckAlarmId,
    priceCheckAlarm,
    exact: exact,
    wakeup: true,
    allowWhileIdle: true, // also fires when the phone is idle (Doze)
    rescheduleOnReboot: true,
    params: {'regular': next.regular},
  );
  if (!ok) debugPrint('Scheduling the price check failed');
}
