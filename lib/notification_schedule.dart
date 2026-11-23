import 'notification_settings.dart';

/// How often prices are checked for the negative-bubble alert while it is on.
const negativeBubbleCheckInterval = Duration(minutes: 15);

/// The first time strictly after [after] on the grid
/// `anchor + k * step` (k may be negative).
DateTime nextOnGrid(DateTime after, DateTime anchor, Duration step) {
  final elapsed = after.difference(anchor).inMicroseconds;
  final stepUs = step.inMicroseconds;
  // Dart's `%` on ints is never negative, so this is a floor division.
  final k = (elapsed - elapsed % stepUs) ~/ stepUs;
  return anchor.add(step * (k + 1));
}

/// When the regular notification is due next, or null if it's off.
DateTime? nextRegularNotification({
  required DateTime now,
  required NotificationInterval interval,
  required DateTime anchor,
}) {
  final frequency = interval.frequency;
  return frequency == null ? null : nextOnGrid(now, anchor, frequency);
}

/// The next time the background check should run, and whether the regular
/// notification is due then (otherwise it's only a negative-bubble check).
/// null = nothing is on, so nothing should be scheduled.
({DateTime time, bool regular})? nextPriceCheck({
  required DateTime now,
  required NotificationInterval interval,
  required DateTime anchor,
  required bool negativeBubbleAlert,
}) {
  final regular = nextRegularNotification(
    now: now,
    interval: interval,
    anchor: anchor,
  );
  final alert = negativeBubbleAlert
      ? nextOnGrid(now, anchor, negativeBubbleCheckInterval)
      : null;

  if (regular != null && (alert == null || !alert.isBefore(regular))) {
    return (time: regular, regular: true);
  }
  if (alert != null) return (time: alert, regular: false);
  return null;
}
