import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'package:tala/gold_calculator.dart';
import 'package:tala/main.dart';
import 'package:tala/pages/calculator_page.dart';
import 'package:tala/pages/home_page.dart';
import 'package:tala/prices.dart';

Future<Prices> _fakePrices() async => const Prices(
  ounce: 3535,
  dollar: 271160,
  gold18: 23165400,
  gold24: 30900000,
);

void main() {
  // Fresh, empty saved-settings store for every test.
  setUp(() {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
  });

  test(
    'jewelry price: gold + wage + profit + tax (tax on wage and profit)',
    () {
      final p = calculateJewelryPrice(
        boardPrice: 10000000,
        weight: 2,
        wagePercent: 20,
        profitPercent: 7,
        taxPercent: 10,
      );
      expect(p.goldValue, 20000000); // 10,000,000 × 2
      expect(p.wage, 4000000); // 20% of gold
      expect(p.profit, closeTo(1680000, 0.001)); // 7% of (gold + wage)
      expect(p.tax, closeTo(568000, 0.001)); // 10% of (wage + profit)
      expect(p.total, closeTo(26248000, 0.001));
    },
  );

  test('empty percentages mean zero; weight defaults to 1 gram', () {
    final p = calculateJewelryPrice(boardPrice: 23000000);
    expect(p.total, 23000000);
  });

  test('parses Persian, Arabic and English digits and separators', () {
    expect(parseNumber('۲۳٬۰۰۰٬۰۰۰'), 23000000);
    expect(parseNumber('23,000,000'), 23000000);
    expect(parseNumber('۷٫۵'), 7.5);
    expect(parseNumber('٧.٥'), 7.5);
    expect(parseNumber(''), isNull);
    expect(parseNumber('abc'), isNull);
  });

  test('decimal fields show Persian digits and allow one decimal point', () {
    final f = PersianDecimalFormatter();
    TextEditingValue type(String old, String text) => f.formatEditUpdate(
      TextEditingValue(text: old),
      TextEditingValue(text: text),
    );
    expect(type('', '3.5').text, '۳٫۵');
    expect(type('', '۷٫۲۵').text, '۷٫۲۵');
    expect(type('۳٫۵', '۳٫۵.').text, '۳٫۵'); // second point rejected
    expect(parseNumber(type('', '3.5').text), 3.5);
  });

  test('formatPercent trims trailing zeros', () {
    expect(formatPercent(7), '۷');
    expect(formatPercent(7.5), '۷٫۵');
    expect(formatPercent(7.25), '۷٫۲۵');
  });

  testWidgets('menu opens the calculator, which totals the inputs', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1080, 2400); // Pixel 8
    tester.view.devicePixelRatio = 2.625;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(const MyApp(loadPrices: _fakePrices));
    await tester.pumpAndSettle();

    // ☰ is on the left side of the app bar (right-to-left layout).
    final menu = find.byIcon(Icons.menu);
    expect(tester.getCenter(menu).dx, lessThan(200));
    await tester.tap(menu);
    await tester.pumpAndSettle();
    await tester.tap(find.text('ماشین حساب طلا'));
    await tester.pumpAndSettle();
    expect(find.byType(CalculatorPage), findsOneWidget);
    expect(find.text('قیمت تابلو را وارد کنید'), findsOneWidget);

    Finder field(String label) => find.widgetWithText(TextField, label);
    await tester.enterText(field('قیمت تابلو'), '10000000');
    await tester.enterText(field('وزن'), '2');
    await tester.enterText(field('اجرت'), '20');
    await tester.enterText(field('سود'), '7');
    await tester.enterText(field('مالیات'), '10');
    await tester.pump();

    // Inputs are shown with Persian digits and separators.
    expect(find.text('۱۰٬۰۰۰٬۰۰۰'), findsOneWidget);
    expect(find.text('۲۰'), findsOneWidget); // wage typed as "20"
    expect(find.text('۲۰٬۰۰۰٬۰۰۰ تومان'), findsOneWidget); // gold value
    expect(find.text('۴٬۰۰۰٬۰۰۰ تومان'), findsOneWidget); // wage
    expect(find.text('۱٬۶۸۰٬۰۰۰ تومان'), findsOneWidget); // profit
    expect(find.text('۵۶۸٬۰۰۰ تومان'), findsOneWidget); // tax
    expect(find.text('۲۶٬۲۴۸٬۰۰۰'), findsOneWidget); // total

    // Back returns to the prices page.
    // (pageBack() looks for an English "Back" tooltip; ours is Persian.)
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.byType(HomePage), findsOneWidget);
    expect(find.byType(CalculatorPage), findsNothing);

    await tester.pumpWidget(const SizedBox()); // stop the 30s timer
  });

  testWidgets('calculator remembers the last inputs and can be reset', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1080, 2400);
    tester.view.devicePixelRatio = 2.625;
    addTearDown(tester.view.reset);

    Widget app() => const MaterialApp(home: CalculatorPage());
    Finder field(String label) => find.widgetWithText(TextField, label);

    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    await tester.enterText(field('قیمت تابلو'), '10000000');
    await tester.enterText(field('وزن'), '2');
    await tester.pumpAndSettle();
    expect(find.text('۲۰٬۰۰۰٬۰۰۰'), findsOneWidget); // total

    // "Close" the app, then open the calculator again.
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    expect(find.text('۱۰٬۰۰۰٬۰۰۰'), findsOneWidget); // board price restored
    expect(find.text('۲۰٬۰۰۰٬۰۰۰'), findsOneWidget); // total restored

    // Reset clears the form, and it stays cleared after reopening.
    await tester.tap(find.text('پاک کردن فرم'));
    await tester.pumpAndSettle();
    expect(find.text('قیمت تابلو را وارد کنید'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(app());
    await tester.pumpAndSettle();
    expect(find.text('قیمت تابلو را وارد کنید'), findsOneWidget);
  });
}
