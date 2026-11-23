import 'package:flutter/material.dart';

import '../background.dart';
import '../bubble_alert.dart';
import '../notification_schedule.dart';
import '../notification_settings.dart';
import '../prices.dart';
import '../widgets/app_drawer.dart';

/// App settings: the regular gold price notification and the negative-bubble
/// alert.
class SettingsPage extends StatefulWidget {
  const SettingsPage({
    super.key,
    this.reschedule = scheduleNextPriceCheck,
    this.now = DateTime.now,
  });

  /// Reschedules the background check from the saved settings. Injectable
  /// for tests.
  final Future<void> Function() reschedule;

  /// Injectable for tests.
  final DateTime Function() now;

  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  // null while loading
  NotificationInterval? _interval;
  DateTime? _anchor;
  bool? _negativeAlert;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final interval = await loadNotificationInterval();
    final anchor = await loadNotificationAnchor();
    final negativeAlert = await loadNegativeBubbleAlertEnabled();
    if (!mounted) return;
    setState(() {
      _interval = interval;
      _anchor = anchor;
      _negativeAlert = negativeAlert;
    });
  }

  Future<void> _reschedule() async {
    try {
      await widget.reschedule();
    } catch (e) {
      debugPrint('Rescheduling notifications failed: $e');
    }
  }

  Future<void> _changeInterval(NotificationInterval? interval) async {
    if (interval == null || interval == _interval) return;
    final now = widget.now();
    setState(() {
      _interval = interval;
      _anchor = nextFullHour(now);
    });
    await saveNotificationInterval(interval, now: now);
    await _reschedule();
  }

  Future<void> _changeNegativeAlert(bool enabled) async {
    setState(() => _negativeAlert = enabled);
    await saveNegativeBubbleAlertEnabled(enabled);
    if (enabled) await resetNegativeBubbleAlert();
    await _reschedule();
  }

  /// e.g. "اعلان بعدی: ساعت ۱۴:۰۰"
  String? _nextNotificationText() {
    final interval = _interval;
    final anchor = _anchor;
    if (interval == null || anchor == null) return null;
    final next = nextRegularNotification(
      now: widget.now(),
      interval: interval,
      anchor: anchor,
    );
    if (next == null) return null;
    final mm = next.minute.toString().padLeft(2, '0');
    return toPersianDigits('اعلان بعدی: ساعت ${next.hour}:$mm');
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final nextText = _nextNotificationText();
    return Scaffold(
      appBar: AppBar(
        title: const Text('تنظیمات'),
        backgroundColor: theme.colorScheme.inversePrimary,
      ),
      endDrawer: const AppDrawer(),
      body: ListView(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
            child: Text('اعلان قیمت طلا', style: theme.textTheme.titleSmall),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
            child: Text(
              'قیمت طلای ۱۸ عیار و حباب آن، حتی وقتی برنامه بسته است.',
              style: theme.textTheme.bodySmall,
            ),
          ),
          if (_interval != null)
            RadioGroup<NotificationInterval>(
              groupValue: _interval,
              onChanged: _changeInterval,
              child: Column(
                children: [
                  for (final i in NotificationInterval.values)
                    RadioListTile<NotificationInterval>(
                      value: i,
                      title: Text(i.label),
                    ),
                ],
              ),
            ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            child: Text(
              [
                ?nextText,
                'اعلان‌ها سرِ وقت و از سرِ ساعت بعدی ارسال می‌شوند؛ مثلاً با '
                    '«هر ساعت» در ساعت ۵:۰۰، ۶:۰۰، ۷:۰۰ و … .',
              ].join('\n'),
              style: theme.textTheme.bodySmall,
            ),
          ),
          const Divider(),
          if (_negativeAlert != null)
            SwitchListTile(
              title: const Text('هشدار حباب منفی'),
              subtitle: const Text(
                'وقتی قیمت بازار طلای ۱۸ عیار از قیمت واقعی کمتر شود، یک بار '
                'خبر می‌دهد. هر ۱۵ دقیقه بررسی می‌شود.',
              ),
              value: _negativeAlert!,
              onChanged: _changeNegativeAlert,
            ),
        ],
      ),
    );
  }
}
