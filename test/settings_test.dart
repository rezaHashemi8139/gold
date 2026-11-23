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

  test('intervals: 30 minutes, 1 hour, or off', () {
    expect(
      NotificationInterval.every30Minutes.frequency,
      const Duration(minutes: 30),
    );
    expect(NotificationInterval.hourly.frequency, const Duration(hours: 1));
    expect(NotificationInterval.off.frequency, isNull);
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

    await tester.tap(find.text('خاموش'));
    await tester.pumpAndSettle();
    expect(_selected(tester), NotificationInterval.off);
    expect(await loadNotificationInterval(), NotificationInterval.off);

    await tester.tap(find.text('هر ۳۰ دقیقه'));
    await tester.pumpAndSettle();
    expect(
      await loadNotificationInterval(),
      NotificationInterval.every30Minutes,
    );

    await tester.pumpWidget(const SizedBox()); // stop the 30s timer
  });

  testWidgets('changing the interval reschedules the background task', (
    tester,
  ) async {
    final applied = <NotificationInterval>[];
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) =>
              SettingsPage(applyInterval: (i) async => applied.add(i)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('خاموش'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('خاموش')); // already selected: no-op
    await tester.pumpAndSettle();
    await tester.tap(find.text('هر ساعت'));
    await tester.pumpAndSettle();

    expect(applied, [NotificationInterval.off, NotificationInterval.hourly]);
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
