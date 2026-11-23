import 'package:flutter_test/flutter_test.dart';

import 'package:tala/notification_schedule.dart';
import 'package:tala/notification_settings.dart';

DateTime _t(int hour, [int minute = 0, int second = 0]) =>
    DateTime(2026, 11, 23, hour, minute, second);

void main() {
  final anchor = _t(14); // picked at 13:20 -> counted from 14:00

  DateTime? next(NotificationInterval i, DateTime now) =>
      nextRegularNotification(now: now, interval: i, anchor: anchor);

  test('hourly notifies on the hour: 5:00, 6:00, 7:00 …', () {
    expect(next(NotificationInterval.hourly, _t(4, 59)), _t(5));
    expect(next(NotificationInterval.hourly, _t(5)), _t(6));
    expect(next(NotificationInterval.hourly, _t(5, 0, 3)), _t(6));
    expect(next(NotificationInterval.hourly, _t(6, 30)), _t(7));
  });

  test('short intervals stay on the clock', () {
    expect(next(NotificationInterval.every15Minutes, _t(9, 1)), _t(9, 15));
    expect(next(NotificationInterval.every30Minutes, _t(9, 31)), _t(10));
    // 45 minutes from 14:00 (and backwards): … 13:15, 14:00, 14:45, 15:30 …
    expect(next(NotificationInterval.every45Minutes, _t(13, 20)), _t(14));
    expect(next(NotificationInterval.every45Minutes, _t(14, 50)), _t(15, 30));
  });

  test('long intervals count from the next full hour after picking', () {
    expect(next(NotificationInterval.every5Hours, _t(13, 20)), _t(14));
    expect(next(NotificationInterval.every5Hours, _t(14)), _t(19));
    expect(
      next(NotificationInterval.every5Hours, _t(19)),
      DateTime(2026, 11, 24),
    );
    expect(
      next(NotificationInterval.every12Hours, _t(14)),
      _t(14).add(const Duration(hours: 12)),
    );
  });

  test('off has no next notification', () {
    expect(next(NotificationInterval.off, _t(13)), isNull);
  });

  test('negative-bubble checks fill the gaps every 15 minutes', () {
    expect(
      nextPriceCheck(
        now: _t(14, 1),
        interval: NotificationInterval.hourly,
        anchor: anchor,
        negativeBubbleAlert: true,
      ),
      (time: _t(14, 15), regular: false),
    );
    expect(
      nextPriceCheck(
        now: _t(14, 50),
        interval: NotificationInterval.hourly,
        anchor: anchor,
        negativeBubbleAlert: true,
      ),
      (time: _t(15), regular: true),
    );
  });

  test('without the alert only regular times are scheduled', () {
    expect(
      nextPriceCheck(
        now: _t(14, 1),
        interval: NotificationInterval.hourly,
        anchor: anchor,
        negativeBubbleAlert: false,
      ),
      (time: _t(15), regular: true),
    );
  });

  test('alert alone still checks every 15 minutes; all off = nothing', () {
    expect(
      nextPriceCheck(
        now: _t(14, 1),
        interval: NotificationInterval.off,
        anchor: anchor,
        negativeBubbleAlert: true,
      ),
      (time: _t(14, 15), regular: false),
    );
    expect(
      nextPriceCheck(
        now: _t(14, 1),
        interval: NotificationInterval.off,
        anchor: anchor,
        negativeBubbleAlert: false,
      ),
      isNull,
    );
  });
}
