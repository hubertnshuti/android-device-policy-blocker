import 'package:material_ui/material_ui.dart';

import '../../domain/durations.dart';
import '../../domain/models.dart';
import '../../state/app_state.dart';
import '../widgets/common.dart';
import '../widgets/emergency_exit.dart';
import '../widgets/setup_card.dart';

class DashboardPage extends StatelessWidget {
  const DashboardPage({super.key, required this.onStartFocus});

  final VoidCallback onStartFocus;

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final status = state.status;
    return Scaffold(
      appBar: AppBar(title: const Text('Focus Lock')),
      body: RefreshIndicator(
        onRefresh: state.onResumed,
        child: ListView(children: [
          if (status == null)
            Padding(
              padding: const EdgeInsets.all(32),
              child: Center(child: state.lastError == null ? const CircularProgressIndicator() : Text(state.lastError!)),
            )
          else ...[
            if (!status.isDeviceOwner) SetupCard(command: status.provisionCommand, onCheckAgain: state.onResumed),
            _SessionCard(status: status, onStartFocus: onStartFocus),
            const SectionHeader('Protection'),
            StatusRow(
              icon: Icons.admin_panel_settings,
              title: 'Device Owner',
              subtitle: status.isDeviceOwner ? 'Active: blocks are enforced by Android' : 'Not set up: blocking is unavailable',
              good: status.isDeviceOwner,
            ),
            StatusRow(
              icon: Icons.language,
              title: 'Website filter',
              subtitle: _filterText(status),
              good: switch (status.filter.state) {
                FilterState.running => true,
                FilterState.stopped => (status.session?.domains.isEmpty ?? true) ? null : false,
                _ => false,
              },
            ),
            if (status.lastReport case final report?)
              StatusRow(
                icon: report.ok ? Icons.verified : Icons.report_problem,
                title: 'Last policy check',
                subtitle: '${formatTimestamp(report.at)} (${report.reason})'
                    '${report.ok ? '' : '\n${report.failures.join('\n')}'}',
                good: report.ok,
              ),
          ],
          const SizedBox(height: 24),
        ]),
      ),
    );
  }

  String _filterText(EngineStatus s) => switch (s.filter.state) {
        FilterState.running => 'Running: ${s.filter.blocked} of ${s.filter.queries} lookups blocked',
        FilterState.needsPermission => 'Needs VPN permission (see Settings)',
        FilterState.failed => s.filter.error ?? 'Stopped unexpectedly',
        FilterState.stopped => (s.session?.domains.isEmpty ?? true) ? 'Off (no websites in this session)' : 'Starting...',
      };
}

class _SessionCard extends StatelessWidget {
  const _SessionCard({required this.status, required this.onStartFocus});

  final EngineStatus status;
  final VoidCallback onStartFocus;

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final theme = Theme.of(context);
    final session = status.session;
    final endsAt = state.sessionEndsAt;

    if (session == null || endsAt == null) {
      return Card(
        margin: const EdgeInsets.fromLTRB(16, 16, 16, 0),
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('No focus session', style: theme.textTheme.headlineSmall),
            const SizedBox(height: 4),
            const Text('Everything is available. Start a session to block distractions for a set time.'),
            const SizedBox(height: 16),
            FilledButton.icon(
              onPressed: status.isDeviceOwner ? onStartFocus : null,
              icon: const Icon(Icons.timer),
              label: const Text('Start a focus session'),
            ),
          ]),
        ),
      );
    }

    final total = session.plannedDuration.inMilliseconds;
    final left = endsAt.difference(DateTime.now()).inMilliseconds;
    final progress = total <= 0 ? 0.0 : (1 - left / total).clamp(0.0, 1.0);
    return Card(
      color: theme.colorScheme.primaryContainer,
      margin: const EdgeInsets.fromLTRB(16, 16, 16, 0),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('Focus session active', style: theme.textTheme.titleMedium),
          const SizedBox(height: 8),
          CountdownText(
            endsAt: endsAt,
            style: theme.textTheme.displayMedium?.copyWith(fontWeight: FontWeight.w600, fontFeatures: const [FontFeature.tabularFigures()]),
            onFinished: () => Future.delayed(const Duration(seconds: 2), state.refresh),
          ),
          const SizedBox(height: 8),
          LinearProgressIndicator(value: progress),
          const SizedBox(height: 12),
          Text('${session.packages.length} apps and ${session.domains.length} websites blocked'),
          Text('Ends ${formatTimestamp(endsAt)}', style: theme.textTheme.bodySmall),
          const SizedBox(height: 12),
          Wrap(spacing: 8, children: [
            OutlinedButton.icon(onPressed: onStartFocus, icon: const Icon(Icons.add), label: const Text('Block more')),
            TextButton(
              onPressed: () async {
                if (await showEmergencyExit(context)) {
                  await state.emergencyEnd();
                  if (context.mounted) showMessage(context, 'Session ended early');
                }
              },
              child: const Text('Emergency exit'),
            ),
          ]),
        ]),
      ),
    );
  }
}
