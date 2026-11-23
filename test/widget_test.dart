import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:go_router/go_router.dart';
import 'package:tala/bubble_alert.dart';
import 'package:tala/main.dart';
import 'package:tala/pages/home_page.dart';
import 'package:tala/router.dart';
import 'package:tala/notifications.dart';
import 'package:tala/prices.dart';

/// Fake loader: returns the given dollar values in order and counts calls.
class FakeLoader {
  FakeLoader(this.dollars);
  final List<double?> dollars; // null = simulate a failed request
  int calls = 0;

  Future<Prices> call() async {
    final d = dollars[calls < dollars.length ? calls : dollars.length - 1];
    calls++;
    if (d == null) throw Exception('no internet');
    return Prices(ounce: 3535, dollar: d, gold18: 23165400, gold24: 30900000);
  }
}

/// Tall screen so every card is built (ListView skips off-screen items).
void useTallScreen(WidgetTester tester) {
  tester.view.physicalSize = const Size(800, 2000);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
}

/// Removes the page so its periodic timer is cancelled before the test ends.
Future<void> disposeApp(WidgetTester tester) =>
    tester.pumpWidget(const SizedBox());

void main() {
  test('parses API values with commas and converts Rial to Toman', () {
    final prices = Prices.fromJson({
      'current': {
        'ons': {'p': '3,535.00'},
        'price_dollar_rl': {'p': '2,711,600'},
        'geram18': {'p': '231,654,000'},
        'geram24': {'p': '308,888,000'},
      },
    });

    expect(prices.ounce, 3535.0);
    expect(prices.dollar, 271160);
    expect(prices.gold18, 23165400);
    expect(prices.gold24, 30888800);
  });

  test('calculates real gold prices from ounce and dollar', () {
    const p = Prices(
      ounce: 3535,
      dollar: 271160,
      gold18: 23165400,
      gold24: 30900000,
    );
    // 24k: 3535 $/oz × 271,160 T/$ ÷ 31.1034768 g/oz
    expect(p.realGold24, closeTo(30818117.41, 0.01));
    // 18k: the 24k price × 0.750
    expect(p.realGold18, closeTo(23113588.06, 0.01));
  });

  test('bubble is market minus real price', () {
    const positive = Bubble(market: 30900000, real: 30818117.41);
    expect(positive.amount, closeTo(81882.59, 0.01));
    expect(positive.percent, closeTo(0.2657, 0.0001));
    expect(positive.isPositive, isTrue);

    const negative = Bubble(market: 23000000, real: 23113588.06);
    expect(negative.isPositive, isFalse);
    expect(bubbleText(negative), startsWith('حباب منفی'));
  });

  test('18k notification shows market price, real price and bubble', () {
    const p = Prices(
      ounce: 3535,
      dollar: 271160,
      gold18: 23165400,
      gold24: 30900000,
    );
    final text = gold18NotificationText(p);
    expect(text.title, 'طلای ۱۸ عیار: ۲۳٬۱۶۵٬۴۰۰ تومان');
    expect(
      text.body,
      'قیمت واقعی: ۲۳٬۱۱۳٬۵۸۸ تومان\n'
      'حباب مثبت: ۵۱٬۸۱۲ تومان (۰٫۲۲٪)',
    );
  });

  group('negative bubble alert', () {
    const negative = Bubble(market: 23000000, real: 23113588);
    const positive = Bubble(market: 23200000, real: 23113588);

    test('alerts when the bubble turns negative', () {
      final d = negativeBubbleDecision(bubble: negative, alreadyAlerted: false);
      expect(d.notify, isTrue);
      expect(d.alerted, isTrue);
    });

    test('stays quiet while the bubble remains negative', () {
      final d = negativeBubbleDecision(bubble: negative, alreadyAlerted: true);
      expect(d.notify, isFalse);
      expect(d.alerted, isTrue);
    });

    test('re-arms when the bubble goes back to positive', () {
      final d = negativeBubbleDecision(bubble: positive, alreadyAlerted: true);
      expect(d.notify, isFalse);
      expect(d.alerted, isFalse);
    });

    test('alert text shows market price, real price and bubble', () {
      const p = Prices(
        ounce: 3535,
        dollar: 271160,
        gold18: 23000000,
        gold24: 30900000,
      );
      final text = negativeBubbleAlertText(p);
      expect(text.title, 'حباب طلای ۱۸ عیار منفی شد!');
      expect(
        text.body,
        'قیمت بازار: ۲۳٬۰۰۰٬۰۰۰ تومان\n'
        'قیمت واقعی: ۲۳٬۱۱۳٬۵۸۸ تومان\n'
        'حباب منفی: ۱۱۳٬۵۸۸ تومان (۰٫۴۹٪)',
      );
    });
  });

  test('formatNumber uses Persian digits and separators', () {
    expect(formatNumber(23165400), '۲۳٬۱۶۵٬۴۰۰');
    expect(formatNumber(3535, decimals: 2), '۳٬۵۳۵٫۰۰');
    expect(formatNumber(999), '۹۹۹');
  });

  test('formatTime pads and uses Persian digits', () {
    expect(formatTime(DateTime(2026, 1, 1, 13, 5, 9)), '۱۳:۰۵:۰۹');
  });

  testWidgets('shows all prices in Persian after loading', (tester) async {
    useTallScreen(tester);
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([271160]).call));
    expect(find.byType(CircularProgressIndicator), findsOneWidget);

    await tester.pumpAndSettle();
    expect(find.text('۳٬۵۳۵٫۰۰'), findsOneWidget); // ounce
    expect(find.text('۲۷۱٬۱۶۰'), findsOneWidget); // dollar
    // 18k: market, real, bubble
    expect(find.text('۲۳٬۱۶۵٬۴۰۰'), findsOneWidget);
    expect(find.text('۲۳٬۱۱۳٬۵۸۸'), findsOneWidget);
    expect(find.text('حباب مثبت ۰٫۲۲٪\n۵۱٬۸۱۲ تومان'), findsOneWidget);
    // 24k: market, real, bubble
    expect(find.text('۳۰٬۹۰۰٬۰۰۰'), findsOneWidget);
    expect(find.text('۳۰٬۸۱۸٬۱۱۷'), findsOneWidget);
    expect(find.text('حباب مثبت ۰٫۲۷٪\n۸۱٬۸۸۳ تومان'), findsOneWidget);
    expect(find.textContaining('آخرین به‌روزرسانی'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('two tiles per row, calculated prices last', (tester) async {
    useTallScreen(tester);
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([271160]).call));
    await tester.pumpAndSettle();

    // Each row lists [right tile, left tile] (the app is right-to-left).
    const rows = [
      ['انس طلا', 'دلار آمریکا'],
      ['طلای ۱۸ عیار', 'طلای ۲۴ عیار'],
      ['قیمت واقعی ۱۸ عیار', 'قیمت واقعی ۲۴ عیار'],
    ];
    Offset pos(String t) => tester.getCenter(find.text(t));

    for (var r = 0; r < rows.length; r++) {
      final [right, left] = rows[r];
      expect(pos(right).dy, pos(left).dy, reason: 'same row: $right, $left');
      expect(
        pos(right).dx,
        greaterThan(pos(left).dx),
        reason: '$right should be on the right (first in RTL)',
      );
      if (r > 0) {
        expect(
          pos(right).dy,
          greaterThan(pos(rows[r - 1][0]).dy),
          reason: 'row ${r + 1} should be below row $r',
        );
      }
    }

    await disposeApp(tester);
  });

  testWidgets('melted gold gets its own row between market and real prices', (
    tester,
  ) async {
    useTallScreen(tester);
    await tester.pumpWidget(
      MyApp(
        loadPrices: () async => const Prices(
          ounce: 3535,
          dollar: 271160,
          gold18: 23165400,
          gold24: 30900000,
          meltedGold: 101661000,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('طلای آب‌شده نقدی'), findsOneWidget);
    expect(find.text('۱۰۱٬۶۶۱٬۰۰۰'), findsOneWidget);
    expect(find.text('تومان / مثقال'), findsOneWidget);
    Offset pos(String t) => tester.getCenter(find.text(t));
    expect(pos('طلای آب‌شده نقدی').dy, greaterThan(pos('طلای ۱۸ عیار').dy));
    expect(pos('طلای آب‌شده نقدی').dy, lessThan(pos('قیمت واقعی ۱۸ عیار').dy));
    // The real-price pair is still side by side.
    expect(pos('قیمت واقعی ۱۸ عیار').dy, pos('قیمت واقعی ۲۴ عیار').dy);

    await disposeApp(tester);
  });

  testWidgets('no melted gold tile when it could not be loaded', (
    tester,
  ) async {
    useTallScreen(tester);
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([271160]).call));
    await tester.pumpAndSettle();
    expect(find.text('طلای آب‌شده نقدی'), findsNothing);
    await disposeApp(tester);
  });

  testWidgets('negative bubble is shown in green, positive in red', (
    tester,
  ) async {
    useTallScreen(tester);
    // Dollar 280,000 makes the real price higher than the market price.
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([280000]).call));
    await tester.pumpAndSettle();

    final negative = find.textContaining('حباب منفی');
    expect(negative, findsNWidgets(2)); // 18k and 24k
    for (final t in tester.widgetList<Text>(negative)) {
      expect(t.style?.color, Colors.green.shade700);
    }
    expect(find.textContaining('حباب مثبت'), findsNothing);
    await disposeApp(tester);

    // Default dollar 271,160 gives a positive bubble -> error (red) color.
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([271160]).call));
    await tester.pumpAndSettle();
    final positive = find.textContaining('حباب مثبت');
    final red = Theme.of(tester.element(positive.first)).colorScheme.error;
    for (final t in tester.widgetList<Text>(positive)) {
      expect(t.style?.color, red);
    }
    await disposeApp(tester);
  });

  testWidgets('boxes fit on a phone screen, even with large text', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1080, 2400); // Pixel 8
    tester.view.devicePixelRatio = 2.625;
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);

    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([280000]).call));
    await tester.pumpAndSettle();
    // A RenderFlex overflow would have thrown and failed the test here.
    expect(tester.takeException(), isNull);
    expect(find.text('قیمت واقعی ۲۴ عیار'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('router: app opens on home, unknown address shows not-found', (
    tester,
  ) async {
    useTallScreen(tester);
    await tester.pumpWidget(MyApp(loadPrices: FakeLoader([271160]).call));
    await tester.pumpAndSettle();
    expect(find.byType(HomePage), findsOneWidget);

    GoRouter.of(tester.element(find.byType(HomePage))).go('/no-such-page');
    await tester.pumpAndSettle();
    expect(find.text('صفحه پیدا نشد'), findsOneWidget);

    await tester.tap(find.text('بازگشت به صفحه اصلی'));
    await tester.pumpAndSettle();
    expect(find.byType(HomePage), findsOneWidget);
    expect(Routes.home, '/');

    await disposeApp(tester);
  });

  testWidgets('re-fetches every 30 seconds', (tester) async {
    final loader = FakeLoader([100000, 200000, 300000]);
    await tester.pumpWidget(MyApp(loadPrices: loader.call));
    await tester.pump();
    expect(find.text('۱۰۰٬۰۰۰'), findsOneWidget);

    await tester.pump(const Duration(seconds: 29));
    expect(loader.calls, 1, reason: 'no refresh before 30 seconds');

    await tester.pump(const Duration(seconds: 1));
    await tester.pump();
    expect(loader.calls, 2);
    expect(find.text('۲۰۰٬۰۰۰'), findsOneWidget);

    await tester.pump(const Duration(seconds: 30));
    await tester.pump();
    expect(find.text('۳۰۰٬۰۰۰'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('pulling down the list refreshes prices', (tester) async {
    useTallScreen(tester);
    final loader = FakeLoader([100000, 200000]);
    await tester.pumpWidget(MyApp(loadPrices: loader.call));
    await tester.pump();
    expect(find.text('۱۰۰٬۰۰۰'), findsOneWidget);

    // Must drag past the threshold (a fraction of the screen height).
    await tester.fling(find.text('انس طلا'), const Offset(0, 800), 1000);
    await tester.pumpAndSettle();

    expect(loader.calls, 2);
    expect(find.text('۲۰۰٬۰۰۰'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('keeps old prices when a refresh fails', (tester) async {
    useTallScreen(tester);
    final loader = FakeLoader([100000, null]);
    await tester.pumpWidget(MyApp(loadPrices: loader.call));
    await tester.pump();

    await tester.pump(const Duration(seconds: 30));
    await tester.pump();
    expect(find.text('۱۰۰٬۰۰۰'), findsOneWidget);
    expect(find.textContaining('به‌روزرسانی ناموفق'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('stops polling in background, refreshes on return', (
    tester,
  ) async {
    final loader = FakeLoader([100000, 200000]);
    await tester.pumpWidget(MyApp(loadPrices: loader.call));
    await tester.pump();
    expect(loader.calls, 1);

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    await tester.pump(const Duration(minutes: 5));
    expect(loader.calls, 1, reason: 'no requests while in background');

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pump();
    expect(loader.calls, 2, reason: 'immediate refresh when app returns');
    expect(find.text('۲۰۰٬۰۰۰'), findsOneWidget);

    await disposeApp(tester);
  });

  testWidgets('shows error and retry button when first load fails', (
    tester,
  ) async {
    final loader = FakeLoader([null, 100000]);
    await tester.pumpWidget(MyApp(loadPrices: loader.call));
    await tester.pump();

    expect(find.text('دریافت قیمت‌ها ممکن نشد'), findsOneWidget);
    await tester.tap(find.widgetWithText(FilledButton, 'تلاش مجدد'));
    await tester.pump();
    expect(find.text('۱۰۰٬۰۰۰'), findsOneWidget);

    await disposeApp(tester);
  });
}
