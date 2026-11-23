import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'package:tala/main.dart';
import 'package:tala/notification_settings.dart';
import 'package:tala/pages/settings_page.dart';
import 'package:tala/prices.dart';
import 'package:tala/widgets/app_drawer.dart';

Future<Prices> _fakePrices() async => const Prices(
  ounce: 3535,
  dollar: 271160,
  gold18: 23165400,
  gold24: 30900000,
);

Future<void> _openMenu(WidgetTester tester) async {
  await tester.tap(find.byIcon(Icons.menu));
  await tester.pumpAndSettle();
}

/// The settings list is longer than the test screen, so scroll first.
Future<void> _tapText(WidgetTester tester, String text) async {
  await tester.ensureVisible(find.text(text));
  await tester.pumpAndSettle();
  await tester.tap(find.text(text));
  await tester.pumpAndSettle();
}

NotificationInterval? _selected(WidgetTester tester) => tester
    .widget<RadioGroup<NotificationInterval>>(
      find.byType(RadioGroup<NotificationInterval>),
    )
    .groupValue;

void main() {
  setUp(() {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
    PackageInfo.setMockInitialValues(
      appName: 'tala',
      packageName: 'com.tala.tala',
      version: '1.0.0',
      buildNumber: '1',
      buildSignature: '',
    );
  });

  test(
    'notifications are hourly until the user picks something else',
    () async {
      expect(await loadNotificationInterval(), NotificationInterval.hourly);
      await saveNotificationInterval(NotificationInterval.every30Minutes);
      expect(
        await loadNotificationInterval(),
        NotificationInterval.every30Minutes,
      );
    },
  );

  test('interval options: 15 minutes to 12 hours, or off', () {
    expect(NotificationInterval.values.map((i) => i.frequency).toList(), const [
      Duration(minutes: 15),
      Duration(minutes: 30),
      Duration(minutes: 45),
      Duration(hours: 1),
      Duration(hours: 2),
      Duration(hours: 5),
      Duration(hours: 10),
      Duration(hours: 12),
      null,
    ]);
  });

  test(
    'picking an interval starts its schedule at the next full hour',
    () async {
      await saveNotificationInterval(
        NotificationInterval.every5Hours,
        now: DateTime(2026, 11, 23, 13, 20),
      );
      expect(await loadNotificationAnchor(), DateTime(2026, 11, 23, 14));
    },
  );

  test('negative bubble alert is on until turned off', () async {
    expect(await loadNegativeBubbleAlertEnabled(), isTrue);
    await saveNegativeBubbleAlertEnabled(false);
    expect(await loadNegativeBubbleAlertEnabled(), isFalse);
  });

  testWidgets('settings page is in the menu and saves the interval', (
    tester,
  ) async {
    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();

    await _openMenu(tester);
    await tester.tap(find.text('تنظیمات'));
    await tester.pumpAndSettle();
    expect(find.byType(SettingsPage), findsOneWidget);
    expect(_selected(tester), NotificationInterval.hourly);

    await _tapText(tester, 'خاموش');
    expect(_selected(tester), NotificationInterval.off);
    expect(await loadNotificationInterval(), NotificationInterval.off);

    await _tapText(tester, 'هر ۳۰ دقیقه');
    expect(
      await loadNotificationInterval(),
      NotificationInterval.every30Minutes,
    );

    await tester.pumpWidget(const SizedBox()); // stop the 30s timer
  });

  testWidgets('changing a setting reschedules the background check', (
    tester,
  ) async {
    var reschedules = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsPage(
          reschedule: () async => reschedules++,
          now: () => DateTime(2026, 11, 23, 13, 20),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await _tapText(tester, 'خاموش');
    await _tapText(tester, 'خاموش'); // already selected: no-op
    await _tapText(tester, 'هر ساعت');
    expect(reschedules, 2);

    await _tapText(tester, 'هشدار حباب منفی');
    expect(await loadNegativeBubbleAlertEnabled(), isFalse);
    expect(reschedules, 3);
  });

  testWidgets('shows when the next notification comes', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsPage(
          reschedule: () async {},
          now: () => DateTime(2026, 11, 23, 13, 20),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await _tapText(tester, 'هر ۲ ساعت');
    expect(find.textContaining('اعلان بعدی: ساعت ۱۴:۰۰'), findsOneWidget);

    await _tapText(tester, 'خاموش');
    expect(find.textContaining('اعلان بعدی'), findsNothing);
  });

  testWidgets('menu footer shows the version and developer', (tester) async {
    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();
    await _openMenu(tester);

    final footer = find.text('نسخه ۱.۰.۰  ·  توسعه‌دهنده: $developerName');
    expect(footer, findsOneWidget);
    // At the bottom of the menu, below the theme switch.
    expect(
      tester.getCenter(footer).dy,
      greaterThan(tester.getCenter(find.text('حالت نمایش')).dy),
    );

    await tester.pumpWidget(const SizedBox());
  });
}
