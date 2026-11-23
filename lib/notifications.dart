import 'dart:ui' show Color;

import 'package:flutter_local_notifications/flutter_local_notifications.dart';

import 'prices.dart';

final _plugin = FlutterLocalNotificationsPlugin();

/// Tints the notification icon in the notification shade.
const notificationGold = Color(0xFFD4AF37);

/// Same id every time, so each notification replaces the previous one
/// instead of piling up.
const _gold18NotificationId = 18;

/// Android locks a channel's importance/sound once it is created, so changing
/// them requires a new channel id.
const _channelId = 'gold_price_alerts';

/// Earlier channel (default importance, sound was easy to miss). Removed so it
/// doesn't linger in the phone's notification settings.
const _oldChannelIds = ['gold_price_hourly'];

Future<void> initNotifications() async {
  await _plugin.initialize(
    settings: const InitializationSettings(
      android: AndroidInitializationSettings('ic_notification'),
      iOS: DarwinInitializationSettings(
        // Asked separately via requestNotificationPermission().
        requestAlertPermission: false,
        requestBadgePermission: false,
        requestSoundPermission: false,
      ),
    ),
  );

  final android = _plugin
      .resolvePlatformSpecificImplementation<
        AndroidFlutterLocalNotificationsPlugin
      >();
  for (final id in _oldChannelIds) {
    await android?.deleteNotificationChannel(channelId: id);
  }
}

/// Shows the system "allow notifications?" dialog (Android 13+ / iOS).
Future<void> requestNotificationPermission() async {
  await _plugin
      .resolvePlatformSpecificImplementation<
        AndroidFlutterLocalNotificationsPlugin
      >()
      ?.requestNotificationsPermission();
  await _plugin
      .resolvePlatformSpecificImplementation<
        IOSFlutterLocalNotificationsPlugin
      >()
      ?.requestPermissions(alert: true, sound: true);
}

/// Whether alarms can go off at an exact time (Android 12+ needs a
/// permission for that; older versions always can).
Future<bool> canScheduleExactAlarms() async {
  try {
    return await _plugin
            .resolvePlatformSpecificImplementation<
              AndroidFlutterLocalNotificationsPlugin
            >()
            ?.canScheduleExactNotifications() ??
        false;
  } catch (e) {
    return false;
  }
}

/// Title and body for the 18k gold notification.
({String title, String body}) gold18NotificationText(Prices p) {
  final bubble = Bubble(market: p.gold18, real: p.realGold18);
  return (
    title: 'طلای ۱۸ عیار: ${formatNumber(p.gold18)} تومان',
    body:
        'قیمت واقعی: ${formatNumber(p.realGold18)} تومان\n'
        '${bubbleText(bubble)}',
  );
}

const _negativeBubbleNotificationId = 19;
const _alertChannelId = 'negative_bubble_alerts';

/// Title and body for the "bubble turned negative" alert.
({String title, String body}) negativeBubbleAlertText(Prices p) {
  final bubble = Bubble(market: p.gold18, real: p.realGold18);
  return (
    title: 'حباب طلای ۱۸ عیار منفی شد!',
    body:
        'قیمت بازار: ${formatNumber(p.gold18)} تومان\n'
        'قیمت واقعی: ${formatNumber(p.realGold18)} تومان\n'
        '${bubbleText(bubble)}',
  );
}

Future<void> showNegativeBubbleAlert(Prices p) async {
  final text = negativeBubbleAlertText(p);
  await _plugin.show(
    id: _negativeBubbleNotificationId,
    title: text.title,
    body: text.body,
    notificationDetails: NotificationDetails(
      android: AndroidNotificationDetails(
        _alertChannelId,
        'هشدار حباب منفی',
        channelDescription:
            'وقتی قیمت بازار طلای ۱۸ عیار از قیمت واقعی کمتر شود',
        color: notificationGold,
        importance: Importance.max,
        priority: Priority.max,
        playSound: true,
        enableVibration: true,
        styleInformation: BigTextStyleInformation(text.body),
      ),
      iOS: const DarwinNotificationDetails(
        presentAlert: true,
        presentBanner: true,
        presentSound: true,
      ),
    ),
  );
}

Future<void> showGold18Notification(Prices p) async {
  final text = gold18NotificationText(p);
  await _plugin.show(
    id: _gold18NotificationId,
    title: text.title,
    body: text.body,
    notificationDetails: NotificationDetails(
      android: AndroidNotificationDetails(
        _channelId,
        'قیمت طلا',
        channelDescription: 'اعلان دوره‌ای قیمت طلای ۱۸ عیار و حباب آن',
        color: notificationGold,
        // High = plays the sound and pops up at the top of the screen.
        importance: Importance.high,
        priority: Priority.high,
        playSound: true,
        enableVibration: true,
        // Lets the two-line body show fully when the notification is expanded.
        styleInformation: BigTextStyleInformation(text.body),
      ),
      iOS: const DarwinNotificationDetails(
        presentAlert: true,
        presentBanner: true,
        presentSound: true,
      ),
    ),
  );
}
