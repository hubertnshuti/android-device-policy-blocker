import 'package:material_ui/material_ui.dart';

import '../../domain/durations.dart';
import '../../domain/models.dart';
import '../../state/app_state.dart';
import '../widgets/app_picker.dart';
import '../widgets/common.dart';

/// Choose a duration, apps and websites, then start (or add to) a focus session.
class FocusPage extends StatefulWidget {
  const FocusPage({super.key, required this.onStarted});

  final VoidCallback onStarted;

  @override
  State<FocusPage> createState() => _FocusPageState();
}

class _FocusPageState extends State<FocusPage> {
  int? _minutes;
  final Set<String> _appGroups = {};
  final Set<String> _extraApps = {};
  final Set<String> _domainGroups = {};
  bool _starting = false;

  Set<String> _packages(FocusConfig config) => {
        for (final g in config.appGroups.where((g) => _appGroups.contains(g.id))) ...g.items,
        ..._extraApps,
      };

  Set<String> _domains(FocusConfig config) => {
        for (final g in config.domainGroups.where((g) => _domainGroups.contains(g.id))) ...g.items,
      };

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final config = state.config;
    final minutes = _minutes ?? config.lastMinutes;
    final packages = _packages(config);
    final domains = _domains(config);
    final active = state.status?.session != null;
    final isOwner = state.status?.isDeviceOwner ?? false;
    final theme = Theme.of(context);

    return Scaffold(
      appBar: AppBar(title: Text(active ? 'Add to session' : 'Focus session')),
      body: ListView(padding: const EdgeInsets.only(bottom: 120), children: [
        if (active)
          const Padding(
            padding: EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: Text('A session is running. Anything you add is blocked too, and the session ends at '
                'whichever end time is later. Nothing can be removed from a running session.'),
          ),
        const SectionHeader('How long'),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            for (final preset in durationPresets)
              ChoiceChip(
                label: Text(formatMinutes(preset)),
                selected: minutes == preset,
                onSelected: (_) => setState(() => _minutes = preset),
              ),
            ChoiceChip(
              label: Text(durationPresets.contains(minutes) ? 'Custom' : 'Custom: ${formatMinutes(minutes)}'),
              selected: !durationPresets.contains(minutes),
              onSelected: (_) async {
                final custom = await _askCustomDuration(context, minutes);
                if (custom != null) setState(() => _minutes = custom);
              },
            ),
          ]),
        ),
        SectionHeader('Apps (${packages.length})', trailing: TextButton.icon(
          onPressed: () async {
            final picked = await pickApps(context, initial: _extraApps, title: 'Apps for this session');
            if (picked != null) setState(() => _extraApps..clear()..addAll(picked));
          },
          icon: const Icon(Icons.apps),
          label: const Text('Choose apps'),
        )),
        if (config.appGroups.isEmpty && _extraApps.isEmpty)
          const Padding(padding: EdgeInsets.symmetric(horizontal: 16), child: Text('Choose apps, or create app groups in the Apps tab.')),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            for (final g in config.appGroups)
              FilterChip(
                label: Text('${g.name} (${g.items.length})'),
                selected: _appGroups.contains(g.id),
                onSelected: (v) => setState(() => v ? _appGroups.add(g.id) : _appGroups.remove(g.id)),
              ),
            for (final pkg in _extraApps)
              InputChip(
                avatar: AppIcon(app: state.appsByPackage[pkg], size: 20),
                label: Text(state.labelFor(pkg)),
                onDeleted: () => setState(() => _extraApps.remove(pkg)),
              ),
          ]),
        ),
        SectionHeader('Websites (${domains.length})'),
        if (config.domainGroups.isEmpty)
          const Padding(padding: EdgeInsets.symmetric(horizontal: 16), child: Text('Create website groups in the Websites tab.')),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Wrap(spacing: 8, runSpacing: 8, children: [
            for (final g in config.domainGroups)
              FilterChip(
                label: Text('${g.name} (${g.items.length})'),
                selected: _domainGroups.contains(g.id),
                onSelected: (v) => setState(() => v ? _domainGroups.add(g.id) : _domainGroups.remove(g.id)),
              ),
          ]),
        ),
        if (!isOwner)
          Padding(
            padding: const EdgeInsets.all(16),
            child: Text('Finish the one-time setup on the Home tab before starting a session.',
                style: TextStyle(color: theme.colorScheme.error)),
          ),
      ]),
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'focus-fab',
        onPressed: !isOwner || _starting || (packages.isEmpty && domains.isEmpty)
            ? null
            : () => _start(context, state, minutes, packages, domains),
        icon: _starting ? const SizedBox.square(dimension: 20, child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.lock_clock),
        label: Text(active ? 'Add for ${formatMinutes(minutes)}' : 'Start ${formatMinutes(minutes)}'),
      ),
    );
  }

  Future<void> _start(BuildContext context, AppState state, int minutes, Set<String> packages, Set<String> domains) async {
    final ok = await confirm(
      context,
      title: 'Start focus session?',
      message: '${packages.length} apps and ${domains.length} websites will be blocked for ${formatMinutes(minutes)}.\n\n'
          'You will not be able to undo this from Settings, by restarting the phone or by clearing app data. '
          'Only the emergency exit can end it early.',
      action: 'Start',
    );
    if (!ok || !context.mounted) return;
    setState(() => _starting = true);
    final outcome = await state.startSession(minutes: minutes, packages: packages, domains: domains);
    if (!mounted) return;
    setState(() => _starting = false);
    if (!context.mounted) return;
    if (!outcome.ok) {
      showMessage(context, outcome.message);
      return;
    }
    final notes = [
      if (outcome.skipped.isNotEmpty) 'Kept available: ${outcome.skipped.keys.map(state.labelFor).join(', ')}',
      ...outcome.failures,
    ];
    if (notes.isNotEmpty) {
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Session started with notes'),
          content: Text(notes.join('\n\n')),
          actions: [TextButton(onPressed: () => Navigator.pop(context), child: const Text('OK'))],
        ),
      );
    } else {
      showMessage(context, 'Focus session started');
    }
    setState(() {
      _appGroups.clear();
      _extraApps.clear();
      _domainGroups.clear();
    });
    widget.onStarted();
  }

  Future<int?> _askCustomDuration(BuildContext context, int current) {
    var hours = current ~/ 60;
    var mins = current % 60;
    return showDialog<int>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setLocal) {
          final total = hours * 60 + mins;
          final valid = total >= minSessionMinutes && total <= maxSessionMinutes;
          return AlertDialog(
            title: const Text('Custom duration'),
            content: Column(mainAxisSize: MainAxisSize.min, children: [
              _Stepper(label: 'Hours', value: hours, max: 24, onChanged: (v) => setLocal(() => hours = v)),
              _Stepper(label: 'Minutes', value: mins, max: 55, step: 5, onChanged: (v) => setLocal(() => mins = v)),
              if (!valid) const Text('Choose between 1 minute and 24 hours.'),
            ]),
            actions: [
              TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
              FilledButton(onPressed: valid ? () => Navigator.pop(context, total) : null, child: const Text('Set')),
            ],
          );
        },
      ),
    );
  }
}

class _Stepper extends StatelessWidget {
  const _Stepper({required this.label, required this.value, required this.max, required this.onChanged, this.step = 1});

  final String label;
  final int value;
  final int max;
  final int step;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) => Row(children: [
        Expanded(child: Text(label)),
        IconButton(onPressed: value - step >= 0 ? () => onChanged(value - step) : null, icon: const Icon(Icons.remove)),
        SizedBox(width: 32, child: Text('$value', textAlign: TextAlign.center, style: Theme.of(context).textTheme.titleMedium)),
        IconButton(onPressed: value + step <= max ? () => onChanged(value + step) : null, icon: const Icon(Icons.add)),
      ]);
}
