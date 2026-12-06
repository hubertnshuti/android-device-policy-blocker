/// Session length presets offered on the Focus screen, in minutes.
const List<int> durationPresets = [15, 30, 60, 120, 180, 360, 720];

const int minSessionMinutes = 1;
const int maxSessionMinutes = 24 * 60;

/// "15 min", "1 h", "2 h 30 min".
String formatMinutes(int minutes) {
  final h = minutes ~/ 60;
  final m = minutes % 60;
  if (h == 0) return '$m min';
  if (m == 0) return '$h h';
  return '$h h $m min';
}

/// "1:59:07" or "4:05" for a countdown.
String formatCountdown(Duration d) {
  final total = d.isNegative ? 0 : d.inSeconds;
  final h = total ~/ 3600;
  final m = (total % 3600) ~/ 60;
  final s = total % 60;
  String two(int v) => v.toString().padLeft(2, '0');
  return h > 0 ? '$h:${two(m)}:${two(s)}' : '$m:${two(s)}';
}

/// "Today 14:05", "Mon 3 Dec 09:30" for history entries.
String formatTimestamp(DateTime t, {DateTime? now}) {
  final today = now ?? DateTime.now();
  String two(int v) => v.toString().padLeft(2, '0');
  final time = '${two(t.hour)}:${two(t.minute)}';
  if (t.year == today.year && t.month == today.month && t.day == today.day) return 'Today $time';
  const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  return '${days[t.weekday - 1]} ${t.day} ${months[t.month - 1]} $time';
}
