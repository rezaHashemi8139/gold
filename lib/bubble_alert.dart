import 'package:shared_preferences/shared_preferences.dart';

import 'notifications.dart';
import 'prices.dart';

/// Remembers whether we already alerted for the current negative period.
const _alertedKey = 'negative_bubble_alerted';

/// Decides whether to send the "bubble is negative" alert.
///
/// Alerts once when the 18k bubble turns negative, stays quiet while it
/// remains negative, and re-arms once the bubble is back to positive.
({bool notify, bool alerted}) negativeBubbleDecision({
  required Bubble bubble,
  required bool alreadyAlerted,
}) {
  if (bubble.isPositive) return (notify: false, alerted: false);
  if (alreadyAlerted) return (notify: false, alerted: true);
  return (notify: true, alerted: true);
}

/// Forgets an earlier alert, so turning the alert back on while the bubble
/// is already negative sends it again.
Future<void> resetNegativeBubbleAlert() async {
  try {
    await SharedPreferencesAsync().remove(_alertedKey);
  } catch (_) {}
}

/// Called by the background check.
Future<void> checkNegativeBubble(Prices p) async {
  final prefs = SharedPreferencesAsync();
  final decision = negativeBubbleDecision(
    bubble: Bubble(market: p.gold18, real: p.realGold18),
    alreadyAlerted: await prefs.getBool(_alertedKey) ?? false,
  );
  if (decision.notify) await showNegativeBubbleAlert(p);
  await prefs.setBool(_alertedKey, decision.alerted);
}
