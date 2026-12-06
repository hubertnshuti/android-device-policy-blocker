import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../domain/durations.dart';
import '../../domain/models.dart';
import '../../state/app_state.dart';
import '../widgets/common.dart';

class SettingsPage extends StatelessWidget {
  const SettingsPage({super.key});

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final status = state.status;
    final sessionActive = status?.session != null;
    return Scaffold(
      appBar: AppBar(title: const Text('Settings')),
      body: ListView(children: [
        const SectionHeader('Status'),
        StatusRow(
          icon: Icons.admin_panel_settings,
          title: 'Device Owner',
          subtitle: (status?.isDeviceOwner ?? false) ? 'Active' : 'Not set up (see Home)',
          good: status?.isDeviceOwner,
        ),
        StatusRow(
          icon: Icons.vpn_lock,
          title: 'Website filter permission',
          subtitle: (status?.filter.hasPermission ?? false)
              ? 'Granted'
              : 'Not granted. As Device Owner it is granted automatically when a session starts; tap to grant now.',
          good: status?.filter.hasPermission,
          onTap: (status?.filter.hasPermission ?? true)
              ? null
              : () async {
                  final granted = await state.api.requestVpnPermission();
                  await state.refresh();
                  if (context.mounted) showMessage(context, granted ? 'Permission granted' : 'Permission not granted');
                },
        ),
        StatusRow(
          icon: Icons.alarm,
          title: 'Exact session timer',
          subtitle: (status?.exactAlarms ?? true) ? 'Available' : 'Unavailable: sessions may end up to a few minutes late',
          good: status?.exactAlarms,
        ),
        const SectionHeader('Diagnostics'),
        ListTile(
          leading: const Icon(Icons.fact_check),
          title: const Text('Check policies now'),
          subtitle: Text(_reportText(status?.lastReport)),
          isThreeLine: !(status?.lastReport?.ok ?? true),
          onTap: () async {
            await state.onResumed();
            if (context.mounted) showMessage(context, state.status?.lastReport?.ok ?? false ? 'Everything is in place' : 'Check finished with problems');
          },
        ),
        ListTile(
          leading: const Icon(Icons.rule),
          title: const Text('Restrictions in force'),
          subtitle: Text((status?.restrictions.isEmpty ?? true) ? 'None (no session running)' : status!.restrictions.join(', ')),
        ),
        ListTile(
          leading: const Icon(Icons.shield),
          title: const Text('Essential apps'),
          subtitle: const Text('Apps that are never blocked, and why'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => _push(context, 'Essential apps', const _ProtectedAppsList()),
        ),
        ListTile(
          leading: const Icon(Icons.history),
          title: const Text('Session history'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => _push(context, 'Session history', const _HistoryList()),
        ),
        ListTile(
          leading: const Icon(Icons.receipt_long),
          title: const Text('Event log'),
          subtitle: const Text('Policy changes, recoveries and failures'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () => _push(context, 'Event log', const _EventList()),
        ),
        const SectionHeader('Configuration'),
        ListTile(
          leading: const Icon(Icons.upload),
          title: const Text('Export groups'),
          subtitle: const Text('Copies app and website groups to the clipboard'),
          onTap: () async {
            await Clipboard.setData(ClipboardData(text: state.config.encode()));
            if (context.mounted) showMessage(context, 'Configuration copied');
          },
        ),
        ListTile(
          leading: const Icon(Icons.download),
          title: const Text('Import groups'),
          subtitle: const Text('Replaces groups with a configuration from the clipboard'),
          onTap: () async {
            final text = (await Clipboard.getData(Clipboard.kTextPlain))?.text;
            final parsed = text == null ? null : FocusConfig.decode(text);
            if (!context.mounted) return;
            if (parsed == null) {
              showMessage(context, 'The clipboard does not contain a Focus Lock configuration');
              return;
            }
            if (await confirm(context, title: 'Replace groups?', message: 'Your current groups will be replaced.', action: 'Replace')) {
              await state.updateConfig(parsed);
              if (context.mounted) showMessage(context, 'Configuration imported');
            }
          },
        ),
        const SectionHeader('Removal'),
        ListTile(
          leading: Icon(Icons.no_encryption, color: Theme.of(context).colorScheme.error),
          title: const Text('Remove Device Owner'),
          subtitle: Text(sessionActive
              ? 'Available when no session is running'
              : 'Releases all blocks and gives up Device Owner so the app can be uninstalled'),
          enabled: !sessionActive && (status?.isDeviceOwner ?? false),
          onTap: () async {
            final ok = await confirm(
              context,
              title: 'Remove Device Owner?',
              message: 'Focus Lock will no longer be able to block anything. Setting it up again needs a computer '
                  'and removing all accounts first.',
              action: 'Remove',
            );
            if (!ok) return;
            final result = await state.api.removeDeviceOwner();
            await state.refresh();
            if (context.mounted) showMessage(context, result.message);
          },
        ),
        const SectionHeader('About'),
        const ListTile(
          leading: Icon(Icons.info_outline),
          title: Text('Focus Lock 1.0.0'),
          subtitle: Text('Open source (MIT) · works offline · no account\ngithub.com/hubertnshuti/android-device-policy-blocker'),
          isThreeLine: true,
        ),
        const SizedBox(height: 24),
      ]),
    );
  }

  String _reportText(ReconcileInfo? r) {
    if (r == null) return 'Not run yet';
    final head = '${r.ok ? 'OK' : 'Problems'} · ${formatTimestamp(r.at)} (${r.reason})';
    return r.ok ? head : '$head\n${r.failures.join('\n')}';
  }

  void _push(BuildContext context, String title, Widget body) => Navigator.of(context).push(MaterialPageRoute<void>(
        builder: (_) => Scaffold(appBar: AppBar(title: Text(title)), body: body),
      ));
}

class _ProtectedAppsList extends StatelessWidget {
  const _ProtectedAppsList();

  @override
  Widget build(BuildContext context) {
    final apps = (AppScope.of(context).apps ?? const <AppEntry>[]).where((a) => a.isProtected).toList();
    return ListView(children: [
      const Padding(
        padding: EdgeInsets.all(16),
        child: Text('These stay available so you can always call for help, receive alarms, type and recover the phone. '
            'Android also refuses to suspend some of them by itself.'),
      ),
      for (final a in apps)
        ListTile(leading: AppIcon(app: a), title: Text(a.label), subtitle: Text(a.protectedReason!)),
    ]);
  }
}

class _HistoryList extends StatelessWidget {
  const _HistoryList();

  @override
  Widget build(BuildContext context) => FutureBuilder<List<HistoryEntry>>(
        future: AppScope.read(context).api.history(),
        builder: (context, snap) {
          final items = snap.data;
          if (items == null) return const Center(child: CircularProgressIndicator());
          if (items.isEmpty) return const Center(child: Text('No finished sessions yet'));
          return ListView(children: [
            for (final h in items)
              ListTile(
                leading: Icon(h.endedEarly ? Icons.warning_amber : Icons.check_circle,
                    color: h.endedEarly ? Theme.of(context).colorScheme.error : Colors.green.shade600),
                title: Text('${formatMinutes(h.planned.inMinutes)} · ${h.appCount} apps, ${h.domainCount} websites'),
                subtitle: Text('${formatTimestamp(h.startedAt)} → ${formatTimestamp(h.endedAt)}'
                    '${h.endedEarly ? ' · ended early' : ''}'),
              ),
          ]);
        },
      );
}

class _EventList extends StatelessWidget {
  const _EventList();

  @override
  Widget build(BuildContext context) => FutureBuilder<List<EventEntry>>(
        future: AppScope.read(context).api.events(),
        builder: (context, snap) {
          final items = snap.data;
          if (items == null) return const Center(child: CircularProgressIndicator());
          if (items.isEmpty) return const Center(child: Text('No events yet'));
          return ListView(children: [
            for (final e in items)
              ListTile(
                dense: true,
                leading: Icon(e.isWarning ? Icons.warning_amber : Icons.info_outline,
                    color: e.isWarning ? Theme.of(context).colorScheme.error : null),
                title: Text(e.message),
                subtitle: Text(formatTimestamp(e.at)),
              ),
          ]);
        },
      );
}
