import 'package:flutter_test/flutter_test.dart';
import 'package:focus_lock/src/domain/durations.dart';

void main() {
  test('formatMinutes', () {
    expect(formatMinutes(15), '15 min');
    expect(formatMinutes(60), '1 h');
    expect(formatMinutes(150), '2 h 30 min');
  });

  test('formatCountdown', () {
    expect(formatCountdown(const Duration(hours: 1, minutes: 59, seconds: 7)), '1:59:07');
    expect(formatCountdown(const Duration(minutes: 4, seconds: 5)), '4:05');
    expect(formatCountdown(const Duration(seconds: -3)), '0:00');
  });

  test('formatTimestamp uses "Today" for the same day', () {
    final now = DateTime(2026, 12, 6, 18);
    expect(formatTimestamp(DateTime(2026, 12, 6, 9, 5), now: now), 'Today 09:05');
    expect(formatTimestamp(DateTime(2026, 12, 3, 14, 30), now: now), 'Thu 3 Dec 14:30');
  });

  test('presets cover the brief and stay within limits', () {
    expect(durationPresets, [15, 30, 60, 120, 180, 360, 720]);
    expect(durationPresets.every((m) => m >= minSessionMinutes && m <= maxSessionMinutes), isTrue);
  });
}
