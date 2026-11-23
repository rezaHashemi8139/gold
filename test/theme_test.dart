import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'package:tala/main.dart';
import 'package:tala/prices.dart';

Future<Prices> _fakePrices() async => const Prices(
  ounce: 3535,
  dollar: 271160,
  gold18: 23165400,
  gold24: 30900000,
);

Brightness _brightness(WidgetTester tester) =>
    Theme.of(tester.element(find.byType(Scaffold).first)).brightness;

Future<void> _openMenu(WidgetTester tester) async {
  await tester.tap(find.byIcon(Icons.menu));
  await tester.pumpAndSettle();
}

void main() {
  setUp(() {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
  });

  testWidgets('menu switches light / dark / system and remembers it', (
    tester,
  ) async {
    tester.platformDispatcher.platformBrightnessTestValue = Brightness.light;
    addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);

    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.light); // follows the phone

    await _openMenu(tester);
    await tester.tap(find.text('تیره'));
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.dark);
    expect(await SharedPreferencesAsync().getString('theme_mode'), 'dark');

    // Reopening the app keeps dark mode.
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.dark);

    // "System" follows the phone again, including when the phone changes.
    await _openMenu(tester);
    await tester.tap(find.text('سیستم'));
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.light);
    tester.platformDispatcher.platformBrightnessTestValue = Brightness.dark;
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.dark);

    // The menu stays open after a choice, so pick again directly.
    await tester.tap(find.text('روشن'));
    await tester.pumpAndSettle();
    expect(_brightness(tester), Brightness.light);
    expect(await SharedPreferencesAsync().getString('theme_mode'), 'light');

    await tester.pumpWidget(const SizedBox()); // stop the 30s timer
  });

  testWidgets('theme switch labels never break onto two lines', (tester) async {
    tester.view.physicalSize = const Size(1080, 2400); // Pixel 8
    tester.view.devicePixelRatio = 2.625;
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);

    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();
    await _openMenu(tester);

    for (final label in ['روشن', 'تیره', 'سیستم']) {
      final paragraph = tester.renderObject<RenderParagraph>(find.text(label));
      final boxes = paragraph.getBoxesForSelection(
        TextSelection(baseOffset: 0, extentOffset: label.length),
      );
      final lines = boxes.map((b) => b.top).toSet();
      expect(lines, hasLength(1), reason: '"$label" wrapped');
    }

    await tester.pumpWidget(const SizedBox());
  });
}
