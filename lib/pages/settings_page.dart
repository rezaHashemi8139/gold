import 'package:flutter/material.dart';

import '../background.dart';
import '../notification_settings.dart';
import '../widgets/app_drawer.dart';

/// App settings. For now: how often the gold price notification is sent.
class SettingsPage extends StatefulWidget {
  const SettingsPage({
    super.key,
    this.applyInterval = applyNotificationInterval,
  });

  /// Reschedules the background task. Injectable for tests.
  final Future<void> Function(NotificationInterval) applyInterval;

  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  NotificationInterval? _interval; // null while loading

  @override
  void initState() {
    super.initState();
    loadNotificationInterval().then((i) {
      if (mounted) setState(() => _interval = i);
    });
  }

  Future<void> _change(NotificationInterval? interval) async {
    if (interval == null || interval == _interval) return;
    setState(() => _interval = interval);
    await saveNotificationInterval(interval);
    try {
      await widget.applyInterval(interval);
    } catch (e) {
      debugPrint('Rescheduling notifications failed: $e');
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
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
              onChanged: _change,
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
              'زمان دقیق ارسال را اندروید تعیین می‌کند و ممکن است چند دقیقه '
              'جابه‌جا شود. با خاموش کردن، هشدار حباب منفی هم ارسال نمی‌شود.',
              style: theme.textTheme.bodySmall,
            ),
          ),
        ],
      ),
    );
  }
}
