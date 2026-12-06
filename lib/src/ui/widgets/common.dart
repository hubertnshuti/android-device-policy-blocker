import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../../domain/durations.dart';
import '../../domain/models.dart';

/// Live countdown to [endsAt]. Calls [onFinished] once when it reaches zero.
class CountdownText extends StatefulWidget {
  const CountdownText({super.key, required this.endsAt, this.style, this.onFinished});

  final DateTime endsAt;
  final TextStyle? style;
  final VoidCallback? onFinished;

  @override
  State<CountdownText> createState() => _CountdownTextState();
}

class _CountdownTextState extends State<CountdownText> {
  late Timer _timer;
  bool _finished = false;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      setState(() {});
      if (!_finished && !widget.endsAt.isAfter(DateTime.now())) {
        _finished = true;
        widget.onFinished?.call();
      }
    });
  }

  @override
  void didUpdateWidget(CountdownText oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.endsAt != widget.endsAt) _finished = false;
  }

  @override
  void dispose() {
    _timer.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Text(
        formatCountdown(widget.endsAt.difference(DateTime.now())),
        style: widget.style,
        semanticsLabel: 'Time remaining ${formatCountdown(widget.endsAt.difference(DateTime.now()))}',
      );
}

class AppIcon extends StatelessWidget {
  const AppIcon({super.key, required this.app, this.size = 40});

  final AppEntry? app;
  final double size;

  @override
  Widget build(BuildContext context) {
    final bytes = app?.icon;
    if (bytes == null) return Icon(Icons.android, size: size);
    return Image.memory(bytes, width: size, height: size, gaplessPlayback: true);
  }
}

class SectionHeader extends StatelessWidget {
  const SectionHeader(this.title, {super.key, this.trailing});

  final String title;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 20, 8, 8),
        child: Row(children: [
          Expanded(
            child: Text(title, style: Theme.of(context).textTheme.titleSmall?.copyWith(color: Theme.of(context).colorScheme.primary)),
          ),
          ?trailing,
        ]),
      );
}

/// A small status line with a colored icon: good, warning or neutral.
class StatusRow extends StatelessWidget {
  const StatusRow({super.key, required this.icon, required this.title, required this.subtitle, this.good, this.onTap});

  final IconData icon;
  final String title;
  final String subtitle;
  final bool? good;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final color = switch (good) { true => Colors.green.shade600, false => scheme.error, null => scheme.onSurfaceVariant };
    return ListTile(
      leading: Icon(icon, color: color),
      title: Text(title),
      subtitle: Text(subtitle),
      onTap: onTap,
      trailing: onTap == null ? null : const Icon(Icons.chevron_right),
    );
  }
}

void showMessage(BuildContext context, String message) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(message)));
}

/// Asks for a short piece of text, such as a group name.
Future<String?> promptText(BuildContext context, {required String title, String initial = '', String label = 'Name', String action = 'Save'}) {
  final controller = TextEditingController(text: initial);
  return showDialog<String>(
    context: context,
    builder: (context) => AlertDialog(
      title: Text(title),
      content: TextField(
        controller: controller,
        autofocus: true,
        decoration: InputDecoration(labelText: label),
        textCapitalization: TextCapitalization.sentences,
        onSubmitted: (v) => Navigator.pop(context, v.trim()),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
        FilledButton(onPressed: () => Navigator.pop(context, controller.text.trim()), child: Text(action)),
      ],
    ),
  );
}

Future<bool> confirm(BuildContext context, {required String title, required String message, String action = 'Continue'}) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: Text(action)),
        ],
      ),
    ) ??
    false;
