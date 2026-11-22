import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';
import 'package:workmanager/workmanager.dart';

import 'bubble_alert.dart';
import 'notifications.dart';
import 'prices.dart';

const hourlyPriceTask = 'hourly-gold-price';

/// Runs in a separate background isolate, even when the app is closed.
/// Must be a top-level function marked as an entry point.
@pragma('vm:entry-point')
void callbackDispatcher() {
  Workmanager().executeTask((task, inputData) async {
    try {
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

/// Schedules the hourly check. Safe to call on every app start: with
/// [ExistingPeriodicWorkPolicy.keep] the existing schedule is left as is.
Future<void> initBackgroundUpdates() async {
  // iOS needs extra Xcode setup (BGTaskScheduler) before this can be enabled.
  if (!Platform.isAndroid) return;

  await Workmanager().initialize(callbackDispatcher);
  await Workmanager().registerPeriodicTask(
    hourlyPriceTask,
    hourlyPriceTask,
    frequency: const Duration(hours: 1),
    constraints: Constraints(networkType: NetworkType.connected),
    existingWorkPolicy: ExistingPeriodicWorkPolicy.keep,
  );
}
