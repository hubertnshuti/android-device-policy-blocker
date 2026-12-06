import 'package:material_ui/material_ui.dart';

import '../../domain/models.dart';
import '../../state/app_state.dart';
import '../widgets/app_picker.dart';
import '../widgets/common.dart';

enum _AppFilter { user, system, all }

/// App groups to reuse in sessions, and every installed app with its current state.
class AppsPage extends StatefulWidget {
  const AppsPage({super.key});

  @override
  State<AppsPage> createState() => _AppsPageState();
}

class _AppsPageState extends State<AppsPage> {
  String _query = '';
  _AppFilter _filter = _AppFilter.user;

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final apps = state.apps;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Apps'),
        actions: [IconButton(onPressed: state.loadApps, icon: const Icon(Icons.refresh), tooltip: 'Reload apps')],
      ),
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'apps-fab',
        onPressed: () => _createGroup(context, state),
        icon: const Icon(Icons.create_new_folder),
        label: const Text('New group'),
      ),
      body: apps == null
          ? const Center(child: CircularProgressIndicator())
          : CustomScrollView(slivers: [
              SliverToBoxAdapter(child: SectionHeader('App groups (${state.config.appGroups.length})')),
              if (state.config.appGroups.isEmpty)
                const SliverToBoxAdapter(
                  child: Padding(
                    padding: EdgeInsets.symmetric(horizontal: 16),
                    child: Text('Groups let you block a set of apps, such as "Social" or "Games", with one tap.'),
                  ),
                ),
              SliverList.list(children: [for (final g in state.config.appGroups) _groupTile(context, state, g)]),
              const SliverToBoxAdapter(child: SectionHeader('Installed apps')),
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: Column(children: [
                    TextField(
                      decoration: const InputDecoration(prefixIcon: Icon(Icons.search), hintText: 'Search apps', border: OutlineInputBorder()),
                      onChanged: (v) => setState(() => _query = v.trim().toLowerCase()),
                    ),
                    const SizedBox(height: 8),
                    SegmentedButton<_AppFilter>(
                      segments: const [
                        ButtonSegment(value: _AppFilter.user, label: Text('Installed')),
                        ButtonSegment(value: _AppFilter.system, label: Text('System')),
                        ButtonSegment(value: _AppFilter.all, label: Text('All')),
                      ],
                      selected: {_filter},
                      onSelectionChanged: (s) => setState(() => _filter = s.first),
                    ),
                  ]),
                ),
              ),
              SliverList.list(children: [for (final app in _visible(apps)) _appTile(context, app)]),
              const SliverToBoxAdapter(child: SizedBox(height: 96)),
            ]),
    );
  }

  Iterable<AppEntry> _visible(List<AppEntry> apps) => apps.where((a) {
        final kindOk = switch (_filter) {
          _AppFilter.user => !a.isSystem,
          _AppFilter.system => a.isSystem,
          _AppFilter.all => true,
        };
        return kindOk && (_query.isEmpty || a.label.toLowerCase().contains(_query) || a.packageName.contains(_query));
      });

  Widget _appTile(BuildContext context, AppEntry app) {
    final scheme = Theme.of(context).colorScheme;
    final (String label, Color color)? badge = app.isBlocked
        ? ('Blocked', scheme.error)
        : app.isProtected
            ? ('Essential', scheme.tertiary)
            : app.isSystem
                ? ('System', scheme.outline)
                : null;
    return ListTile(
      leading: AppIcon(app: app),
      title: Text(app.label),
      subtitle: Text(app.isProtected ? '${app.packageName}\nAlways available: ${app.protectedReason}' : app.packageName),
      isThreeLine: app.isProtected,
      trailing: badge == null
          ? null
          : Text(badge.$1, style: TextStyle(color: badge.$2, fontWeight: FontWeight.w600)),
    );
  }

  Widget _groupTile(BuildContext context, AppState state, BlockGroup group) {
    return ListTile(
      leading: const Icon(Icons.folder),
      title: Text(group.name),
      subtitle: Text(group.items.isEmpty ? 'No apps' : group.items.map(state.labelFor).join(', '), maxLines: 2, overflow: TextOverflow.ellipsis),
      onTap: () async {
        final picked = await pickApps(context, initial: group.items.toSet(), title: group.name);
        if (picked != null) await _replaceGroup(state, group.copyWith(items: picked.toList()));
      },
      trailing: PopupMenuButton<String>(
        onSelected: (action) async {
          if (action == 'rename') {
            final name = await promptText(context, title: 'Rename group', initial: group.name);
            if (name != null && name.isNotEmpty) await _replaceGroup(state, group.copyWith(name: name));
          } else if (action == 'delete') {
            await state.updateConfig(state.config.copyWith(appGroups: state.config.appGroups.where((g) => g.id != group.id).toList()));
          }
        },
        itemBuilder: (_) => const [
          PopupMenuItem(value: 'rename', child: Text('Rename')),
          PopupMenuItem(value: 'delete', child: Text('Delete')),
        ],
      ),
    );
  }

  Future<void> _replaceGroup(AppState state, BlockGroup updated) => state.updateConfig(state.config.copyWith(
        appGroups: [for (final g in state.config.appGroups) g.id == updated.id ? updated : g],
      ));

  Future<void> _createGroup(BuildContext context, AppState state) async {
    final name = await promptText(context, title: 'New app group', action: 'Next');
    if (name == null || name.isEmpty || !context.mounted) return;
    final picked = await pickApps(context, initial: {}, title: name);
    if (picked == null) return;
    final group = BlockGroup(id: DateTime.now().microsecondsSinceEpoch.toString(), name: name, items: picked.toList());
    await state.updateConfig(state.config.copyWith(appGroups: [...state.config.appGroups, group]));
  }
}
