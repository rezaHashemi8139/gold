import 'dart:async';

import 'package:flutter/material.dart';

import '../prices.dart';
import '../widgets/app_drawer.dart';

/// The main page: live prices, refreshed every 30 seconds.
class HomePage extends StatefulWidget {
  const HomePage({super.key, required this.loadPrices});

  /// How often prices are re-fetched while the app is on screen.
  static const refreshInterval = Duration(seconds: 30);

  final Future<Prices> Function() loadPrices;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> with WidgetsBindingObserver {
  Prices? _prices;
  DateTime? _updatedAt;
  bool _failed = false;
  bool _loading = false;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
    _startTimer();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _stopTimer();
    super.dispose();
  }

  /// Polls only while the app is visible: stops in the background,
  /// and fetches immediately when the user comes back.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    switch (state) {
      case AppLifecycleState.resumed:
        if (_timer == null) {
          _load();
          _startTimer();
        }
      case AppLifecycleState.hidden:
      case AppLifecycleState.paused:
      case AppLifecycleState.detached:
        _stopTimer();
      case AppLifecycleState.inactive:
        break; // brief interruptions (e.g. notification shade): keep polling
    }
  }

  void _startTimer() {
    _timer?.cancel();
    _timer = Timer.periodic(HomePage.refreshInterval, (_) => _load());
  }

  void _stopTimer() {
    _timer?.cancel();
    _timer = null;
  }

  Future<void> _load() async {
    if (_loading) return; // don't stack requests if the network is slow
    _loading = true;
    try {
      final prices = await widget.loadPrices();
      if (!mounted) return;
      setState(() {
        _prices = prices;
        _updatedAt = DateTime.now();
        _failed = false;
      });
    } catch (e) {
      debugPrint(
        'Loading prices failed: $e',
      ); // visible in flutter run / logcat
      if (!mounted) return;
      setState(() => _failed = true);
    } finally {
      _loading = false;
    }
  }

  void _retry() {
    setState(() => _failed = false); // show the spinner again
    _load();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('طلا'),
        backgroundColor: Theme.of(context).colorScheme.inversePrimary,
      ),
      // endDrawer = the ☰ button on the left in a right-to-left app.
      endDrawer: const AppDrawer(),
      body: _buildBody(context),
    );
  }

  Widget _buildBody(BuildContext context) {
    final p = _prices;
    if (p == null) {
      return _failed
          ? _ErrorView(onRetry: _retry)
          : const Center(child: CircularProgressIndicator());
    }

    final theme = Theme.of(context);
    final meltedGold = p.meltedGold;
    // Market prices first, calculated prices last.
    final rows = [
      [
        _PriceTile(
          icon: Icons.public,
          title: 'انس طلا',
          value: formatNumber(p.ounce, decimals: 2),
          unit: 'دلار',
        ),
        _PriceTile(
          icon: Icons.attach_money,
          title: 'دلار آمریکا',
          value: formatNumber(p.dollar),
          unit: 'تومان',
        ),
      ],
      [
        _PriceTile(
          icon: Icons.diamond_outlined,
          title: 'طلای ۱۸ عیار',
          value: formatNumber(p.gold18),
          unit: 'تومان / گرم',
        ),
        _PriceTile(
          icon: Icons.diamond_outlined,
          title: 'طلای ۲۴ عیار',
          value: formatNumber(p.gold24),
          unit: 'تومان / گرم',
        ),
      ],
      // Full width, so the 18k/24k pairs below stay side by side.
      if (meltedGold != null)
        [
          _PriceTile(
            icon: Icons.local_fire_department_outlined,
            title: 'طلای آب‌شده نقدی',
            value: formatNumber(meltedGold),
            unit: 'تومان / مثقال',
          ),
        ],
      [
        _realPriceTile(
          karat: '۱۸',
          market: p.gold18,
          real: p.realGold18,
          brightness: theme.brightness,
        ),
        _realPriceTile(
          karat: '۲۴',
          market: p.gold24,
          real: p.realGold24,
          brightness: theme.brightness,
        ),
      ],
    ];

    return RefreshIndicator(
      onRefresh: _load,
      child: CustomScrollView(
        // Pull-to-refresh must work even when the tiles don't fill the screen.
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverPadding(
            padding: const EdgeInsets.all(12),
            sliver: SliverList.list(
              children: [
                // Up to two boxes per row. Each row is exactly as tall as its
                // content (both boxes equal), so nothing overflows even with
                // large text in the phone's settings.
                for (final row in rows)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: IntrinsicHeight(
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          for (var i = 0; i < row.length; i++) ...[
                            if (i > 0) const SizedBox(width: 8),
                            Expanded(child: row[i]),
                          ],
                        ],
                      ),
                    ),
                  ),
              ],
            ),
          ),
          SliverToBoxAdapter(
            child: Column(
              children: [
                Text(
                  'آخرین به‌روزرسانی: ${formatTime(_updatedAt!)}',
                  style: theme.textTheme.bodySmall,
                ),
                if (_failed)
                  Text(
                    'به‌روزرسانی ناموفق بود؛ دوباره تلاش می‌شود',
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: theme.colorScheme.error,
                    ),
                  ),
                const SizedBox(height: 16),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// Calculated real price tile, with the bubble underneath.
Widget _realPriceTile({
  required String karat,
  required double market,
  required double real,
  required Brightness brightness,
}) {
  final bubble = Bubble(market: market, real: real);
  // Dark green is hard to read on a dark background, so use a lighter one.
  final green = brightness == Brightness.dark
      ? Colors.green.shade300
      : Colors.green.shade700;
  return _PriceTile(
    icon: Icons.calculate_outlined,
    title: 'قیمت واقعی $karat عیار',
    value: formatNumber(real),
    unit: 'تومان / گرم',
    note: shortBubbleText(bubble),
    noteColor: bubble.isPositive ? null : green,
    noteIsError: bubble.isPositive,
  );
}

/// Compact two-line bubble text for the small tiles, e.g.
/// "حباب مثبت ۰٫۶۵٪\n۱۴۹٬۵۴۷ تومان"
String shortBubbleText(Bubble b) =>
    '${b.isPositive ? 'حباب مثبت' : 'حباب منفی'} '
    '${formatNumber(b.percent.abs(), decimals: 2)}٪\n'
    '${formatNumber(b.amount.abs())} تومان';

/// 13:05:09 -> "۱۳:۰۵:۰۹"
String formatTime(DateTime t) {
  String two(int n) => n.toString().padLeft(2, '0');
  return toPersianDigits('${two(t.hour)}:${two(t.minute)}:${two(t.second)}');
}

/// A square price tile: icon, title, big number, unit, optional note.
class _PriceTile extends StatelessWidget {
  const _PriceTile({
    required this.icon,
    required this.title,
    required this.value,
    required this.unit,
    this.note,
    this.noteColor,
    this.noteIsError = false,
  });

  final IconData icon;
  final String title;
  final String value;
  final String unit;

  /// Optional extra lines under the price (e.g. the bubble).
  final String? note;
  final Color? noteColor;
  final bool noteIsError;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(icon, size: 20, color: theme.colorScheme.primary),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    title,
                    style: theme.textTheme.bodyMedium,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            // Shrinks long numbers to fit instead of overflowing the box.
            FittedBox(
              fit: BoxFit.scaleDown,
              alignment: AlignmentDirectional.centerStart,
              child: Text(
                value,
                style: theme.textTheme.titleLarge?.copyWith(
                  fontWeight: FontWeight.bold,
                ),
              ),
            ),
            Text(unit, style: theme.textTheme.bodySmall),
            if (note != null) ...[
              const SizedBox(height: 6),
              Text(
                note!,
                style: theme.textTheme.bodySmall?.copyWith(
                  color: noteIsError ? theme.colorScheme.error : noteColor,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _ErrorView extends StatelessWidget {
  const _ErrorView({required this.onRetry});

  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.wifi_off, size: 48),
            const SizedBox(height: 12),
            const Text('دریافت قیمت‌ها ممکن نشد'),
            const SizedBox(height: 4),
            const Text(
              'اتصال اینترنت را بررسی کنید',
              textAlign: TextAlign.center,
            ),
            const SizedBox(height: 16),
            FilledButton(onPressed: onRetry, child: const Text('تلاش مجدد')),
          ],
        ),
      ),
    );
  }
}
