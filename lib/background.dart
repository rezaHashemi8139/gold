import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';
import 'package:workmanager/workmanager.dart';

import 'bubble_alert.dart';
import 'notification_settings.dart';
import 'notifications.dart';
import 'prices.dart';

/// Unique name of the periodic task. Kept as it was when the task was
/// hourly-only, so phones that already have it scheduled get it updated
/// instead of ending up with two tasks.
const priceNotificationTask = 'hourly-gold-price';

/// Runs in a separate background isolate, even when the app is closed.
/// Must be a top-level function marked as an entry point.
@pragma('vm:entry-point')
void callbackDispatcher() {
  Workmanager().executeTask((task, inputData) async {
    try {
      // In case a run was already queued when notifications were turned off.
      if (await loadNotificationInterval() == NotificationInterval.off) {
        return true;
      }
      final prices = await fetchPrices();
      await initNotifications();
      await showGold18Notification(prices);
      await checkNegativeBubble(prices);
      return true;
    } catch (e) {
      debugPrint('Background price check failed: $e');
      return false; // WorkManager will retry later
    }
  });
}

/// Schedules the background check using the saved interval. Safe to call on
/// every app start.
Future<void> initBackgroundUpdates() async {
  // iOS needs extra Xcode setup (BGTaskScheduler) before this can be enabled.
  if (!Platform.isAndroid) return;

  await Workmanager().initialize(callbackDispatcher);
  await applyNotificationInterval(await loadNotificationInterval());
}

/// Reschedules (or cancels) the background check. Called at start-up and
/// whenever the setting changes.
Future<void> applyNotificationInterval(NotificationInterval interval) async {
  if (!Platform.isAndroid) return;

  final frequency = interval.frequency;
  if (frequency == null) {
    await Workmanager().cancelByUniqueName(priceNotificationTask);
    return;
  }
  await Workmanager().registerPeriodicTask(
    priceNotificationTask,
    priceNotificationTask,
    frequency: frequency,
    constraints: Constraints(networkType: NetworkType.connected),
    // Applies a changed frequency without resetting the schedule; an
    // unchanged one is left alone (same effect as the old `keep`).
    existingWorkPolicy: ExistingPeriodicWorkPolicy.update,
  );
}
